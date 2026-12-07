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
package org.apache.commons.collections.list;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedList;
import java.util.List;

import junit.framework.TestCase;

/**
 * Verifies that the commons-collections {@link SetUniqueList} embedded in the
 * aggregate jar does not recurse infinitely (StackOverflowError) when a
 * SetUniqueList is added to itself.
 *
 * @see <a href="https://issues.apache.org/jira/browse/COLLECTIONS-701">COLLECTIONS-701</a>
 */
public class TestSetUniqueListSelfAdd extends TestCase {

    public void testCollections701() {
        SetUniqueList uniqueList =
            new SetUniqueList(new ArrayList(), new HashSet());
        Integer obj1 = Integer.valueOf(1);
        Integer obj2 = Integer.valueOf(2);
        uniqueList.add(obj1);
        uniqueList.add(obj2);
        assertEquals(2, uniqueList.size());
        addSelf(uniqueList);
        assertEquals(3, uniqueList.size());

        List list = new LinkedList();
        SetUniqueList decoratedList = SetUniqueList.decorate(list);
        String s1 = "Apple";
        String s2 = "Lemon";
        String s3 = "Orange";
        String s4 = "Strawberry";
        decoratedList.add(s1);
        decoratedList.add(s2);
        decoratedList.add(s3);
        assertEquals(3, decoratedList.size());
        decoratedList.set(1, s4);
        assertEquals(3, decoratedList.size());
        addSelf(decoratedList);
        assertEquals(4, decoratedList.size());
    }

    public void testAddSelfToEmptyList() {
        SetUniqueList uniqueList = SetUniqueList.decorate(new LinkedList());
        assertTrue(addSelf(uniqueList));
        assertEquals(1, uniqueList.size());
        assertSame(uniqueList, uniqueList.get(0));
    }

    public void testAddSelfAtIndex() {
        SetUniqueList uniqueList = SetUniqueList.decorate(new ArrayList());
        uniqueList.add("a");
        uniqueList.add("b");
        try {
            uniqueList.add(1, uniqueList);
        } catch (StackOverflowError e) {
            fail("SetUniqueList.add(int, Object) recursed infinitely when "
                + "adding the list to itself");
        }
        assertEquals(3, uniqueList.size());
        assertEquals("a", uniqueList.get(0));
        assertSame(uniqueList, uniqueList.get(1));
        assertEquals("b", uniqueList.get(2));
    }

    public void testAddAllContainingSelf() {
        SetUniqueList uniqueList = SetUniqueList.decorate(new ArrayList());
        uniqueList.add("a");
        try {
            assertTrue(uniqueList.addAll(Collections.singletonList(uniqueList)));
        } catch (StackOverflowError e) {
            fail("SetUniqueList.addAll(Collection) recursed infinitely when "
                + "adding the list to itself");
        }
        assertEquals(2, uniqueList.size());
        assertSame(uniqueList, uniqueList.get(1));

        SetUniqueList other = SetUniqueList.decorate(new ArrayList());
        other.add("x");
        try {
            assertTrue(other.addAll(0, Collections.singletonList(other)));
        } catch (StackOverflowError e) {
            fail("SetUniqueList.addAll(int, Collection) recursed infinitely "
                + "when adding the list to itself");
        }
        assertEquals(2, other.size());
        assertSame(other, other.get(0));
    }

    public void testUniquenessStillEnforced() {
        SetUniqueList uniqueList = SetUniqueList.decorate(new ArrayList());
        assertTrue(uniqueList.add("a"));
        assertFalse(uniqueList.add("a"));
        uniqueList.add(0, "a");
        assertEquals(1, uniqueList.size());
        uniqueList.add(0, "b");
        assertEquals(2, uniqueList.size());
        assertEquals("b", uniqueList.get(0));
        assertEquals("a", uniqueList.get(1));
        assertTrue(uniqueList.contains("a"));
        assertTrue(uniqueList.contains("b"));
        assertTrue(uniqueList.asSet().contains("a"));
        assertTrue(uniqueList.asSet().contains("b"));
        assertEquals(2, uniqueList.asSet().size());
    }

    /**
     * Adds the given list to itself, failing the test instead of propagating
     * the StackOverflowError of an unpatched SetUniqueList.
     */
    private static boolean addSelf(SetUniqueList uniqueList) {
        try {
            return uniqueList.add(uniqueList);
        } catch (StackOverflowError e) {
            fail("SetUniqueList.add(Object) recursed infinitely when adding "
                + "the list to itself");
            return false;
        }
    }
}
