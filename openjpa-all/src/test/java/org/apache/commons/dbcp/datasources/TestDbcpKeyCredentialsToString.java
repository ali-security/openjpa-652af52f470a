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
package org.apache.commons.dbcp.datasources;

import junit.framework.TestCase;

/**
 * Verifies that the commons-dbcp pool keys embedded in the aggregate jar do
 * not disclose database credentials (user name, password) through
 * {@code toString()}.
 *
 * @see <a href="https://github.com/apache/commons-dbcp/commit/a4c5af0da1de3a7f50c72fc7edaa1f653ca276dd">commons-dbcp a4c5af0</a>
 */
public class TestDbcpKeyCredentialsToString extends TestCase {

    private static final String DATASOURCE = "sealDataSource";
    private static final String USER = "sealUserScott";
    private static final String PASSWORD = "sealSecretTiger";

    public void testPoolKeyToStringOmitsUserName() {
        String s = new PoolKey(DATASOURCE, USER).toString();
        assertTrue("User name disclosed: " + s, s.indexOf(USER) < 0);
        assertTrue(s, s.indexOf(DATASOURCE) >= 0);
    }

    public void testUserPassKeyToStringOmitsCredentials() {
        String s = new UserPassKey(USER, PASSWORD).toString();
        assertTrue("User name disclosed: " + s, s.indexOf(USER) < 0);
        assertTrue("Password disclosed", s.indexOf(PASSWORD) < 0);
    }

    public void testKeysStillIdentifiedByUserName() {
        assertEquals(new PoolKey(DATASOURCE, USER),
            new PoolKey(DATASOURCE, USER));
        assertFalse(new PoolKey(DATASOURCE, USER).equals(
            new PoolKey(DATASOURCE, "otherUser")));
        assertEquals(new PoolKey(DATASOURCE, USER).hashCode(),
            new PoolKey(DATASOURCE, USER).hashCode());

        UserPassKey key = new UserPassKey(USER, PASSWORD);
        assertEquals(USER, key.getUsername());
        assertEquals(PASSWORD, key.getPassword());
        assertEquals(key, new UserPassKey(USER, "otherPassword"));
        assertFalse(key.equals(new UserPassKey("otherUser", PASSWORD)));
        assertEquals(key.hashCode(),
            new UserPassKey(USER, "otherPassword").hashCode());
    }
}
