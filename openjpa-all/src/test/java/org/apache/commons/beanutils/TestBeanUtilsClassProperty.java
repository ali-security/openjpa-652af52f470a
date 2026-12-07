/*
 * Licensed to the Apache Software Foundation (ASF) under one
 * or more contributor license agreements.  See the NOTICE file
 * distributed with this work for additional information
 * regarding copyright ownership.  The ASF licenses this file
 * to you under the Apache License, Version 2.0 (the
 * "License"); you may not use this file except in compliance
 * with the License.  You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing,
 * software distributed under the License is distributed on an
 * "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
 * KIND, either express or implied.  See the License for the
 * specific language governing permissions and limitations
 * under the License.
 */
package org.apache.commons.beanutils;

import java.beans.PropertyDescriptor;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;

import junit.framework.TestCase;

/**
 * Verifies that the commons-beanutils classes embedded in the aggregate jar do
 * not expose the {@code class} property of a bean, so the bean's
 * {@code ClassLoader} cannot be reached or manipulated through property
 * expressions such as {@code class.classLoader.*}.
 *
 * @see <a href="https://nvd.nist.gov/vuln/detail/CVE-2014-0114">CVE-2014-0114</a>
 * @see <a href="https://nvd.nist.gov/vuln/detail/CVE-2019-10086">CVE-2019-10086</a>
 * @see <a href="https://issues.apache.org/jira/browse/BEANUTILS-520">BEANUTILS-520</a>
 */
public class TestBeanUtilsClassProperty extends TestCase {

    /** The nested property path used to reach and manipulate the class loader. */
    private static final String CLASS_LOADER_EXPLOIT =
        "class.classLoader.defaultAssertionStatus";

    public void testClassPropertyNotReadableByDefault() throws Exception {
        SimpleBean bean = new SimpleBean();
        try {
            new PropertyUtilsBean().getProperty(bean, "class");
            fail("Could access the class property through PropertyUtilsBean");
        } catch (NoSuchMethodException ex) {
            // expected
        }
        try {
            new BeanUtilsBean().getProperty(bean, "class");
            fail("Could access the class property through BeanUtilsBean");
        } catch (NoSuchMethodException ex) {
            // expected
        }
        try {
            PropertyUtils.getProperty(bean, "class");
            fail("Could access the class property through PropertyUtils");
        } catch (NoSuchMethodException ex) {
            // expected
        }
        try {
            BeanUtils.getProperty(bean, "class");
            fail("Could access the class property through BeanUtils");
        } catch (NoSuchMethodException ex) {
            // expected
        }
    }

    public void testClassPropertyDescriptorSuppressedByDefault() throws Exception {
        PropertyUtilsBean pub = new PropertyUtilsBean();
        assertNull(pub.getPropertyDescriptor(new SimpleBean(), "class"));
        assertNoClassDescriptor(pub.getPropertyDescriptors(SimpleBean.class));
        assertNoClassDescriptor(pub.getPropertyDescriptors(new Object()));
        assertNoClassDescriptor(
            PropertyUtils.getPropertyDescriptors(SimpleBean.class));
        assertFalse(pub.isReadable(new SimpleBean(), "class"));
        // regular properties are still available
        assertTrue(pub.isReadable(new SimpleBean(), "name"));
        assertTrue(pub.isWriteable(new SimpleBean(), "name"));
    }

    public void testClassLoaderNotReachableThroughNestedProperty()
        throws Exception {
        try {
            new PropertyUtilsBean().getNestedProperty(new SimpleBean(),
                "class.classLoader");
            fail("Could access the class loader through PropertyUtilsBean");
        } catch (NoSuchMethodException ex) {
            // expected
        }
        try {
            new BeanUtilsBean().getNestedProperty(new SimpleBean(),
                "class.classLoader");
            fail("Could access the class loader through BeanUtilsBean");
        } catch (NoSuchMethodException ex) {
            // expected
        }
    }

    public void testPopulateCannotManipulateClassLoader() throws Exception {
        RecordingClassLoader loader = new RecordingClassLoader();
        Object bean = createBean(loader);
        Map<String, Object> props = new HashMap<String, Object>();
        props.put(CLASS_LOADER_EXPLOIT, "true");

        new BeanUtilsBean().populate(bean, props);
        assertFalse("Class loader was manipulated via populate()",
            loader.isInvoked());

        BeanUtils.populate(bean, props);
        assertFalse("Class loader was manipulated via BeanUtils.populate()",
            loader.isInvoked());
    }

    public void testPopulateIgnoresClassProperty() throws Exception {
        SimpleBean bean = new SimpleBean();
        Map<String, Object> props = new HashMap<String, Object>();
        props.put("class", "java.lang.Runtime");
        props.put("name", "test");
        new BeanUtilsBean().populate(bean, props);
        assertEquals("test", bean.getName());
    }

    public void testSetPropertyCannotManipulateClassLoader() throws Exception {
        RecordingClassLoader loader = new RecordingClassLoader();
        Object bean = createBean(loader);
        BeanUtilsBean bub = new BeanUtilsBean();

        bub.setProperty(bean, CLASS_LOADER_EXPLOIT, "true");
        assertFalse("Class loader was manipulated via setProperty()",
            loader.isInvoked());

        bub.copyProperty(bean, CLASS_LOADER_EXPLOIT, "true");
        assertFalse("Class loader was manipulated via copyProperty()",
            loader.isInvoked());

        try {
            new PropertyUtilsBean().setNestedProperty(bean,
                CLASS_LOADER_EXPLOIT, Boolean.TRUE);
            fail("Could set a property of the class loader through the "
                + "class property");
        } catch (NoSuchMethodException ex) {
            // expected
        }
        assertFalse("Class loader was manipulated via setNestedProperty()",
            loader.isInvoked());
    }

    public void testDescribeDoesNotExposeClassProperty() throws Exception {
        SimpleBean bean = new SimpleBean();
        bean.setName("test");
        Map<?, ?> result = new BeanUtilsBean().describe(bean);
        assertFalse("describe() exposes the class property",
            result.containsKey("class"));
        assertEquals("test", result.get("name"));
    }

    public void testWrapDynaBeanCannotAccessClassProperty() {
        WrapDynaBean dynaBean = new WrapDynaBean(new SimpleBean());
        try {
            dynaBean.get("class");
            fail("Could access the class property via WrapDynaBean");
        } catch (IllegalArgumentException ex) {
            // expected
        }
    }

    /**
     * Applications can explicitly opt out of the protection by removing the
     * {@link SuppressPropertiesBeanIntrospector#SUPPRESS_CLASS} introspector.
     * This also proves that the exploit checks above are able to detect a
     * manipulation of the class loader.
     */
    public void testRemoveSuppressClassIntrospectorReenablesAccess()
        throws Exception {
        BeanUtilsBean bub = new BeanUtilsBean();
        assertTrue(bub.getPropertyUtils().removeBeanIntrospector(
            SuppressPropertiesBeanIntrospector.SUPPRESS_CLASS));

        SimpleBean bean = new SimpleBean();
        assertSame(SimpleBean.class,
            bub.getPropertyUtils().getProperty(bean, "class"));
        assertEquals(SimpleBean.class.toString(),
            bub.getProperty(bean, "class"));

        RecordingClassLoader loader = new RecordingClassLoader();
        Map<String, Object> props = new HashMap<String, Object>();
        props.put(CLASS_LOADER_EXPLOIT, "true");
        bub.populate(createBean(loader), props);
        assertTrue("Opt-out instance should reach the class loader",
            loader.isInvoked());

        // the default instances are not affected by the opt-out
        try {
            new PropertyUtilsBean().getProperty(bean, "class");
            fail("Could access the class property through PropertyUtilsBean");
        } catch (NoSuchMethodException ex) {
            // expected
        }
    }

    private static void assertNoClassDescriptor(
        PropertyDescriptor[] descriptors) {
        for (int i = 0; i < descriptors.length; i++) {
            assertFalse("'class' property must be suppressed",
                "class".equals(descriptors[i].getName()));
        }
    }

    /**
     * Creates a bean whose class is defined by the given class loader.
     */
    private static Object createBean(ClassLoader loader) {
        Object bean = Proxy.newProxyInstance(loader,
            new Class<?>[] { Runnable.class }, new InvocationHandler() {
                public Object invoke(Object proxy, Method method,
                    Object[] args) {
                    if ("equals".equals(method.getName())) {
                        return Boolean.valueOf(proxy == args[0]);
                    }
                    if ("hashCode".equals(method.getName())) {
                        return Integer.valueOf(System.identityHashCode(proxy));
                    }
                    if ("toString".equals(method.getName())) {
                        return "ClassPropertyBean";
                    }
                    return null;
                }
            });
        assertSame("Wrong class loader", loader,
            bean.getClass().getClassLoader());
        return bean;
    }

    /**
     * Simple bean with a single read/write property.
     */
    public static class SimpleBean {

        private String name;

        public String getName() {
            return name;
        }

        public void setName(String name) {
            this.name = name;
        }
    }

    /**
     * A class loader which records whether one of its properties was
     * manipulated.
     */
    public static class RecordingClassLoader extends ClassLoader {

        private boolean invoked;

        public RecordingClassLoader() {
            super(TestBeanUtilsClassProperty.class.getClassLoader());
        }

        @Override
        public void setDefaultAssertionStatus(boolean enabled) {
            invoked = true;
        }

        public boolean isInvoked() {
            return invoked;
        }
    }
}
