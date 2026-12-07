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
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;

import junit.framework.TestCase;

/**
 * Verifies that the commons-beanutils classes embedded in the aggregate jar do
 * not expose the {@code declaringClass} property of {@code enum} constants, so
 * the {@code ClassLoader} cannot be reached or manipulated through property
 * expressions such as {@code testEnum.declaringClass.classLoader.*}.
 *
 * @see <a href="https://nvd.nist.gov/vuln/detail/CVE-2025-48734">CVE-2025-48734</a>
 */
public class TestBeanUtilsEnumDeclaringClass extends TestCase {

    /** The nested property path used to reach the class loader. */
    private static final String CLASS_LOADER_PATH =
        "testEnum.declaringClass.classLoader";

    /** The nested property path used to manipulate the class loader. */
    private static final String CLASS_LOADER_EXPLOIT =
        "value.declaringClass.classLoader.defaultAssertionStatus";

    /**
     * By default opt-in to security that does not allow access to
     * "declaringClass".
     */
    public void testSuppressDeclaringClassPropertyByDefaultFromBeanUtilsBean()
        throws Exception {
        Fixture fixture = new Fixture();
        BeanUtilsBean bub = new BeanUtilsBean();
        try {
            bub.getProperty(fixture, CLASS_LOADER_PATH);
            fail("Could access the class loader through BeanUtilsBean");
        } catch (NoSuchMethodException ex) {
            // expected
        }
        try {
            bub.getPropertyUtils().getNestedProperty(fixture, CLASS_LOADER_PATH);
            fail("Could access the class loader through PropertyUtilsBean");
        } catch (NoSuchMethodException ex) {
            // expected
        }
    }

    /**
     * By default opt-in to security that does not allow access to
     * "declaringClass".
     */
    public void testSuppressDeclaringClassPropertyByDefaultFromPropertyUtilsBean()
        throws Exception {
        Fixture fixture = new Fixture();
        PropertyUtilsBean propertyUtilsBean = new PropertyUtilsBean();
        try {
            propertyUtilsBean.getNestedProperty(fixture, CLASS_LOADER_PATH);
            fail("Could access the class loader through PropertyUtilsBean");
        } catch (NoSuchMethodException ex) {
            // expected
        }
        try {
            propertyUtilsBean.getNestedProperty(fixture,
                "testEnum.declaringClass");
            fail("Could access the declaringClass property through "
                + "PropertyUtilsBean");
        } catch (NoSuchMethodException ex) {
            // expected
        }
        try {
            propertyUtilsBean.getProperty(TestEnum.A,
                "declaringClass.classLoader");
            fail("Could access the class loader of an enum constant");
        } catch (NoSuchMethodException ex) {
            // expected
        }
    }

    public void testDeclaringClassNotReadableThroughStaticFacades()
        throws Exception {
        Fixture fixture = new Fixture();
        try {
            PropertyUtils.getNestedProperty(fixture, CLASS_LOADER_PATH);
            fail("Could access the class loader through PropertyUtils");
        } catch (NoSuchMethodException ex) {
            // expected
        }
        try {
            PropertyUtils.getProperty(TestEnum.B, "declaringClass");
            fail("Could access the declaringClass property through "
                + "PropertyUtils");
        } catch (NoSuchMethodException ex) {
            // expected
        }
        try {
            BeanUtils.getProperty(fixture, "testEnum.declaringClass");
            fail("Could access the declaringClass property through BeanUtils");
        } catch (NoSuchMethodException ex) {
            // expected
        }
    }

    public void testDeclaringClassPropertyDescriptorSuppressedByDefault()
        throws Exception {
        assertTrue(SuppressPropertiesBeanIntrospector.SUPPRESS_DECLARING_CLASS
            .getSuppressedProperties().contains("declaringClass"));
        PropertyUtilsBean pub = new PropertyUtilsBean();
        assertNull(pub.getPropertyDescriptor(TestEnum.A, "declaringClass"));
        assertNoDescriptor(pub.getPropertyDescriptors(TestEnum.class),
            "declaringClass");
        assertNoDescriptor(pub.getPropertyDescriptors(TestEnum.C),
            "declaringClass");
        assertNoDescriptor(PropertyUtils.getPropertyDescriptors(TestEnum.class),
            "declaringClass");
        // the class property stays suppressed as well
        assertNoDescriptor(pub.getPropertyDescriptors(TestEnum.class), "class");
        assertFalse(pub.isReadable(new Fixture(), "testEnum.declaringClass"));
        // regular properties are still available
        Fixture fixture = new Fixture();
        assertSame(TestEnum.A, pub.getProperty(fixture, "testEnum"));
        assertEquals("A", new BeanUtilsBean().getProperty(fixture, "testEnum"));
        pub.setProperty(fixture, "testEnum", TestEnum.C);
        assertSame(TestEnum.C, fixture.getTestEnum());
    }

    public void testDescribeDoesNotExposeDeclaringClassProperty()
        throws Exception {
        Map<?, ?> result = new BeanUtilsBean().describe(TestEnum.A);
        assertFalse("describe() exposes the declaringClass property",
            result.containsKey("declaringClass"));
    }

    public void testPopulateCannotManipulateClassLoader() throws Exception {
        RecordingEnumClassLoader loader = new RecordingEnumClassLoader();
        Holder bean = new Holder(loader.loadEnumConstant());
        Map<String, Object> props = new HashMap<String, Object>();
        props.put(CLASS_LOADER_EXPLOIT, "true");

        new BeanUtilsBean().populate(bean, props);
        assertFalse("Class loader was manipulated via populate()",
            loader.isInvoked());

        BeanUtils.populate(bean, props);
        assertFalse("Class loader was manipulated via BeanUtils.populate()",
            loader.isInvoked());
    }

    public void testSetPropertyCannotManipulateClassLoader() throws Exception {
        RecordingEnumClassLoader loader = new RecordingEnumClassLoader();
        Holder bean = new Holder(loader.loadEnumConstant());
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
                + "declaringClass property");
        } catch (NoSuchMethodException ex) {
            // expected
        }
        assertFalse("Class loader was manipulated via setNestedProperty()",
            loader.isInvoked());
    }

    /**
     * Allow opt-out to make your app less secure but allow access to
     * "declaringClass".
     */
    public void testAllowAccessToDeclaringClassPropertyFromBeanUtilsBean()
        throws Exception {
        BeanUtilsBean bub = new BeanUtilsBean();
        PropertyUtilsBean propertyUtilsBean = bub.getPropertyUtils();
        assertTrue(propertyUtilsBean.removeBeanIntrospector(
            SuppressPropertiesBeanIntrospector.SUPPRESS_DECLARING_CLASS));
        Fixture fixture = new Fixture();
        String string = bub.getProperty(fixture, "testEnum.declaringClass");
        assertEquals("class " + TestEnum.class.getName(), string);
        Object teClass = propertyUtilsBean.getNestedProperty(fixture,
            "testEnum.declaringClass");
        assertSame(TestEnum.class, teClass);
        ClassLoader classLoader = ((Class<?>) teClass).getClassLoader();
        assertNotNull(classLoader);
        assertNotNull(bub.getProperty(fixture, CLASS_LOADER_PATH));
        assertTrue(propertyUtilsBean.getNestedProperty(fixture,
            CLASS_LOADER_PATH) instanceof ClassLoader);
    }

    /**
     * Allow opt-out to make your app less secure but allow access to
     * "declaringClass".
     */
    public void testAllowAccessToDeclaringClassPropertyFromPropertyUtilsBean()
        throws Exception {
        PropertyUtilsBean propertyUtilsBean = new PropertyUtilsBean();
        assertTrue(propertyUtilsBean.removeBeanIntrospector(
            SuppressPropertiesBeanIntrospector.SUPPRESS_DECLARING_CLASS));
        Fixture fixture = new Fixture();
        Object cls = propertyUtilsBean.getNestedProperty(fixture,
            "testEnum.declaringClass");
        assertSame(TestEnum.class, cls);
        ClassLoader classLoader = ((Class<?>) cls).getClassLoader();
        assertNotNull(classLoader);
        assertTrue(propertyUtilsBean.getNestedProperty(fixture,
            CLASS_LOADER_PATH) instanceof ClassLoader);

        // the default instances are not affected by the opt-out
        try {
            new PropertyUtilsBean().getNestedProperty(fixture,
                "testEnum.declaringClass");
            fail("Could access the declaringClass property through "
                + "PropertyUtilsBean");
        } catch (NoSuchMethodException ex) {
            // expected
        }
    }

    /**
     * Applications can explicitly opt out of the protection by removing the
     * {@link SuppressPropertiesBeanIntrospector#SUPPRESS_DECLARING_CLASS}
     * introspector. This also proves that the exploit checks above are able to
     * detect a manipulation of the class loader.
     */
    public void testRemoveSuppressDeclaringClassIntrospectorReenablesAccess()
        throws Exception {
        BeanUtilsBean bub = new BeanUtilsBean();
        assertTrue(bub.getPropertyUtils().removeBeanIntrospector(
            SuppressPropertiesBeanIntrospector.SUPPRESS_DECLARING_CLASS));

        RecordingEnumClassLoader loader = new RecordingEnumClassLoader();
        Holder bean = new Holder(loader.loadEnumConstant());
        assertSame(loader, bub.getPropertyUtils().getNestedProperty(bean,
            "value.declaringClass.classLoader"));

        Map<String, Object> props = new HashMap<String, Object>();
        props.put(CLASS_LOADER_EXPLOIT, "true");
        bub.populate(bean, props);
        assertTrue("Opt-out instance should reach the class loader",
            loader.isInvoked());
    }

    private static void assertNoDescriptor(PropertyDescriptor[] descriptors,
        String name) {
        for (int i = 0; i < descriptors.length; i++) {
            assertFalse("'" + name + "' property must be suppressed",
                name.equals(descriptors[i].getName()));
        }
    }

    /**
     * Bean with a read/write property of an {@code enum} type.
     */
    public static class Fixture {

        private String name = "default";

        private TestEnum testEnum = TestEnum.A;

        public String getName() {
            return name;
        }

        public TestEnum getTestEnum() {
            return testEnum;
        }

        public void setName(String name) {
            this.name = name;
        }

        public void setTestEnum(TestEnum testEnum) {
            this.testEnum = testEnum;
        }
    }

    /**
     * Bean holding an arbitrary value, e.g. an {@code enum} constant whose class
     * is defined by a specific class loader.
     */
    public static class Holder {

        private Object value;

        public Holder(Object value) {
            this.value = value;
        }

        public Object getValue() {
            return value;
        }

        public void setValue(Object value) {
            this.value = value;
        }
    }

    /**
     * A class loader which defines its own copy of {@link TestEnum} and records
     * whether one of its properties was manipulated.
     */
    public static class RecordingEnumClassLoader extends ClassLoader {

        private static final String ENUM_CLASS_NAME = TestEnum.class.getName();

        private boolean invoked;

        public RecordingEnumClassLoader() {
            super(TestBeanUtilsEnumDeclaringClass.class.getClassLoader());
        }

        /**
         * Returns an {@code enum} constant whose class was defined by this
         * class loader.
         */
        public Object loadEnumConstant() throws ClassNotFoundException {
            Class<?> enumClass = loadClass(ENUM_CLASS_NAME);
            assertNotSame("Enum must be defined by the recording loader",
                TestEnum.class, enumClass);
            assertSame("Wrong class loader", this, enumClass.getClassLoader());
            Object constant = enumClass.getEnumConstants()[0];
            assertSame(enumClass, ((Enum<?>) constant).getDeclaringClass());
            return constant;
        }

        @Override
        protected synchronized Class<?> loadClass(String name, boolean resolve)
            throws ClassNotFoundException {
            if (!ENUM_CLASS_NAME.equals(name)) {
                return super.loadClass(name, resolve);
            }
            Class<?> c = findLoadedClass(name);
            if (c == null) {
                byte[] bytes = readClassBytes(name);
                c = defineClass(name, bytes, 0, bytes.length);
            }
            if (resolve) {
                resolveClass(c);
            }
            return c;
        }

        @Override
        public void setDefaultAssertionStatus(boolean enabled) {
            invoked = true;
        }

        public boolean isInvoked() {
            return invoked;
        }

        private static byte[] readClassBytes(String name)
            throws ClassNotFoundException {
            String resource = name.replace('.', '/') + ".class";
            InputStream in = TestBeanUtilsEnumDeclaringClass.class
                .getClassLoader().getResourceAsStream(resource);
            if (in == null) {
                throw new ClassNotFoundException(name);
            }
            try {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buffer = new byte[4096];
                int read;
                while ((read = in.read(buffer)) != -1) {
                    out.write(buffer, 0, read);
                }
                return out.toByteArray();
            } catch (IOException ex) {
                throw new ClassNotFoundException(name, ex);
            } finally {
                try {
                    in.close();
                } catch (IOException ex) {
                    // ignore
                }
            }
        }
    }
}
