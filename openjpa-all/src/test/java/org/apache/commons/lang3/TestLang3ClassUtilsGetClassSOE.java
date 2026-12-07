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
package org.apache.commons.lang3;

import java.util.Map;

import junit.framework.TestCase;

/**
 * Verifies that the commons-lang3 {@link ClassUtils} embedded in the
 * aggregate jar resolves long dotted class names iteratively instead of
 * recursing once per '.', which ended in a StackOverflowError.
 *
 * @see <a href="https://nvd.nist.gov/vuln/detail/CVE-2025-48924">CVE-2025-48924</a>
 */
public class TestLang3ClassUtilsGetClassSOE extends TestCase {

    /** Number of '.' separators in the attack class name. */
    private static final int NUM_LEVELS = 5000;

    /**
     * Stack size of the thread running the lookup; far too small for one
     * recursive getClass() frame per '.', ample for the iterative lookup.
     */
    private static final long STACK_SIZE = 256 * 1024;

    public void testGetClassLongDottedNameDoesNotOverflowStack()
        throws Exception {
        // Each '.' used to cost one recursive getClass() call; run on a small
        // stack so a recursive implementation fails with StackOverflowError
        // instead of ClassNotFoundException.
        GetClassRunner runner = new GetClassRunner(
            StringUtils.repeat("a.", NUM_LEVELS) + "b");
        Thread thread = new Thread(null, runner,
            "TestLang3ClassUtilsGetClassSOE-getClass", STACK_SIZE);
        thread.start();
        thread.join(5 * 60 * 1000L);
        assertFalse("getClass() did not finish", thread.isAlive());
        assertNull("Unexpected error: " + runner.error, runner.error);
        assertTrue("ClassNotFoundException expected", runner.classNotFound);
    }

    public void testGetClassStillResolvesNames() throws Exception {
        assertEquals(String.class, ClassUtils.getClass("java.lang.String"));
        assertEquals(int.class, ClassUtils.getClass("int"));
        assertEquals(int[][].class, ClassUtils.getClass("int[][]"));
        assertEquals(String[].class,
            ClassUtils.getClass("java.lang.String[]"));
        assertEquals(String[].class,
            ClassUtils.getClass("[Ljava.lang.String;"));
        // '.' used as inner class separator
        assertEquals(Map.Entry.class,
            ClassUtils.getClass("java.util.Map.Entry"));
        assertEquals(Map.Entry[].class,
            ClassUtils.getClass("java.util.Map.Entry[]"));
        assertEquals(Map.Entry.class, ClassUtils.getClass(
            Thread.currentThread().getContextClassLoader(),
            "java.util.Map.Entry", false));
        try {
            ClassUtils.getClass("hello.world");
            fail("ClassNotFoundException expected");
        } catch (ClassNotFoundException expected) {
            // expected
        }
    }

    /**
     * Calls {@link ClassUtils#getClass(String)} and records the outcome.
     */
    private static class GetClassRunner implements Runnable {
        private final String className;
        volatile Throwable error;
        volatile boolean classNotFound;

        GetClassRunner(String className) {
            this.className = className;
        }

        public void run() {
            try {
                ClassUtils.getClass(className);
            } catch (ClassNotFoundException e) {
                classNotFound = true;
            } catch (Throwable t) {
                error = t;
            }
        }
    }
}
