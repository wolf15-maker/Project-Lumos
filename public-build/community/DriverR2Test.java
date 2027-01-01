// SPDX-License-Identifier: GPL-3.0-or-later
package org.projectlumos.community.rust013;
import java.io.*;
import java.nio.file.*;
public final class DriverR2Test {
    public static void main(String[] args)throws Exception{
        File d=Files.createTempDirectory("driver-test").toFile();
        File f=new File(d,"data"); 
        DriverR2.copyExact(new ByteArrayInputStream(new byte[]{1,2,3}),f,3);
        if(f.length()!=3)throw new AssertionError();
        for(int n:new int[]{2,4}) {try{DriverR2.copyExact(new ByteArrayInputStream(new byte[]{1,2,3}),f,n);throw new AssertionError("accepted invalid size");}catch(IOException expected){}}
        if(DriverR2.verified(d))throw new AssertionError();
        try{DriverR2.unpack(f,new File(d,"out"));throw new AssertionError("accepted invalid digest");}catch(IOException expected){}
        f.delete();d.delete();
        System.out.println("R2_TEST_PASS: exact length, truncated/oversize, absent driver, wrong hash");
    }
}
