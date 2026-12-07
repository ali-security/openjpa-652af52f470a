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
package org.apache.commons.dbcp;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.Driver;
import java.sql.SQLException;
import java.util.Properties;

import junit.framework.TestCase;

import org.apache.commons.pool.impl.GenericObjectPool;

/**
 * Verifies that the commons-dbcp classes embedded in the aggregate jar do not
 * disclose database credentials (user name, password) through
 * {@code toString()}, which is routinely written to logs and exception
 * messages.
 *
 * @see <a href="https://github.com/apache/commons-dbcp/commit/a4c5af0da1de3a7f50c72fc7edaa1f653ca276dd">commons-dbcp a4c5af0</a>
 */
public class TestDbcpCredentialsToString extends TestCase {

    private static final String URL = "jdbc:fake:sealdb";
    private static final String USER = "sealUserScott";
    private static final String PASSWORD = "sealSecretTiger";
    private static final String DRIVER_NAME = "Fake JDBC Driver";

    public void testDelegatingConnectionToStringOmitsUserName() {
        DelegatingConnection conn = new DelegatingConnection(newFakeConnection());
        String s = conn.toString();
        assertNoUserName(s);
        assertTrue(s, s.indexOf(URL) >= 0);
        assertTrue(s, s.indexOf(DRIVER_NAME) >= 0);
    }

    public void testNestedDelegatingConnectionToStringOmitsUserName() {
        DelegatingConnection conn = new DelegatingConnection(
            new DelegatingConnection(newFakeConnection()));
        String s = conn.toString();
        assertNoUserName(s);
        assertTrue(s, s.indexOf(URL) >= 0);
    }

    public void testClosedConnectionMessageOmitsUserName() throws Exception {
        DelegatingConnection conn = new DelegatingConnection(
            new DelegatingConnection(newFakeConnection()));
        conn.close();
        try {
            conn.createStatement();
            fail("Statement created on a closed connection");
        } catch (SQLException e) {
            assertNoUserName(e.getMessage());
        }
    }

    public void testPooledConnectionToStringOmitsCredentials() throws Exception {
        Properties props = new Properties();
        props.setProperty("user", USER);
        props.setProperty("password", PASSWORD);
        GenericObjectPool pool = new GenericObjectPool(null);
        try {
            ConnectionFactory connFactory =
                new DriverConnectionFactory(newFakeDriver(), URL, props);
            new PoolableConnectionFactory(connFactory, pool, null, null,
                false, true);
            PoolingDataSource ds = new PoolingDataSource(pool);
            Connection conn = ds.getConnection();
            try {
                String s = conn.toString();
                assertNoUserName(s);
                assertNoPassword(s);
                assertTrue(s, s.indexOf(URL) >= 0);
            } finally {
                conn.close();
            }
        } finally {
            pool.close();
        }
    }

    public void testDriverConnectionFactoryToStringOmitsCredentials()
        throws Exception {
        Properties props = new Properties();
        props.setProperty("user", USER);
        props.setProperty("password", PASSWORD);
        props.setProperty("ssl", "true");
        DriverConnectionFactory factory =
            new DriverConnectionFactory(newFakeDriver(), URL, props);

        String s = factory.toString();
        assertNoUserName(s);
        assertNoPassword(s);
        assertTrue(s, s.indexOf(URL) >= 0);
        assertTrue(s, s.indexOf("ssl=true") >= 0);

        // The connection properties themselves must be left untouched so
        // that connections are still created with the credentials.
        assertEquals(USER, props.getProperty("user"));
        assertEquals(PASSWORD, props.getProperty("password"));
        Connection conn = factory.createConnection();
        assertNotNull(conn);
        assertEquals(USER, factory._props.getProperty("user"));
        assertEquals(PASSWORD, factory._props.getProperty("password"));
    }

    public void testDriverConnectionFactoryToStringNullProperties() {
        DriverConnectionFactory factory =
            new DriverConnectionFactory(newFakeDriver(), URL, null);
        String s = factory.toString();
        assertTrue(s, s.indexOf(URL) >= 0);
        assertTrue(s, s.endsWith(";null]"));
    }

    private static void assertNoUserName(String s) {
        assertNotNull(s);
        assertTrue("User name disclosed: " + s, s.indexOf(USER) < 0);
        assertTrue("User name disclosed: " + s, s.indexOf("UserName=") < 0);
    }

    private static void assertNoPassword(String s) {
        assertNotNull(s);
        assertTrue("Password disclosed", s.indexOf(PASSWORD) < 0);
    }

    private static Driver newFakeDriver() {
        return (Driver) newProxy(Driver.class, new InvocationHandler() {
            public Object invoke(Object proxy, Method method, Object[] args) {
                String name = method.getName();
                if ("connect".equals(name)) {
                    return newFakeConnection();
                }
                if ("acceptsURL".equals(name)) {
                    return Boolean.TRUE;
                }
                return defaultValue(proxy, method, args, "FakeDriver");
            }
        });
    }

    private static Connection newFakeConnection() {
        final DatabaseMetaData meta = (DatabaseMetaData) newProxy(
            DatabaseMetaData.class, new InvocationHandler() {
                public Object invoke(Object proxy, Method method,
                    Object[] args) {
                    String name = method.getName();
                    if ("getURL".equals(name)) {
                        return URL;
                    }
                    if ("getUserName".equals(name)) {
                        return USER;
                    }
                    if ("getDriverName".equals(name)) {
                        return DRIVER_NAME;
                    }
                    return defaultValue(proxy, method, args,
                        "FakeDatabaseMetaData");
                }
            });
        return (Connection) newProxy(Connection.class, new InvocationHandler() {
            public Object invoke(Object proxy, Method method, Object[] args) {
                String name = method.getName();
                if ("getMetaData".equals(name)) {
                    return meta;
                }
                if ("getAutoCommit".equals(name)) {
                    return Boolean.TRUE;
                }
                return defaultValue(proxy, method, args, "FakeConnection");
            }
        });
    }

    private static Object newProxy(Class iface, InvocationHandler handler) {
        return Proxy.newProxyInstance(
            TestDbcpCredentialsToString.class.getClassLoader(),
            new Class[] { iface }, handler);
    }

    private static Object defaultValue(Object proxy, Method method,
        Object[] args, String label) {
        String name = method.getName();
        if ("equals".equals(name)) {
            return Boolean.valueOf(proxy == args[0]);
        }
        if ("hashCode".equals(name)) {
            return Integer.valueOf(System.identityHashCode(proxy));
        }
        if ("toString".equals(name)) {
            return label;
        }
        Class type = method.getReturnType();
        if (type == Boolean.TYPE) {
            return Boolean.FALSE;
        }
        if (type == Integer.TYPE) {
            return Integer.valueOf(0);
        }
        if (type == Long.TYPE) {
            return Long.valueOf(0L);
        }
        return null;
    }
}
