package com.classicfoo.jots;
public class SyncPolicyTest {
static void check(boolean b){if(!b)throw new AssertionError();}
public static void main(String[] a){check(SyncPolicy.matches("local","local"));check(!SyncPolicy.matches("local","remote"));check(SyncPolicy.unchanged("base","base"));check(!SyncPolicy.unchanged("base","edited"));check(SyncPolicy.validBody("中文"));check(!SyncPolicy.validBody("中".repeat(50001)));check(!SyncPolicy.validBody("bad\0text"));String id="12345678901234567890123456789012";check(SyncPolicy.conflictId(id,2,3).matches("[0-9a-f]{32}"));check(SyncPolicy.conflictId(id,2,3).equals(SyncPolicy.conflictId(id,2,3)));check(!SyncPolicy.conflictId(id,2,3).equals(SyncPolicy.conflictId(id,2,4)));System.out.println("10 sync policy tests passed");}}
