package com.olgun.netses;
import java.io.*;
import java.util.*;
public final class PortableBackupTest {
 public static void main(String[] args)throws Exception{
  byte[] data=new byte[74000];new Random(17).nextBytes(data);
  char[] pass="Long unique example password".toCharArray();
  ByteArrayOutputStream encoded=new ByteArrayOutputStream();
  ByteArrayInputStream plain=new ByteArrayInputStream(data);
  PortableBackup.write(encoded,pass,plain::read);
  byte[] bytes=encoded.toByteArray();
  ByteArrayOutputStream decoded=new ByteArrayOutputStream();
  long n=PortableBackup.read(new ByteArrayInputStream(bytes),pass,(p,l)->decoded.write(p,0,l));
  if(n!=data.length||!Arrays.equals(data,decoded.toByteArray()))throw new AssertionError("backup round trip");
  reject(bytes,"Wrong unique password".toCharArray());
  byte[] damaged=bytes.clone();damaged[100]^=1;reject(damaged,pass);
  reject(Arrays.copyOf(bytes,bytes.length-5),pass);
  reject(Arrays.copyOf(bytes,bytes.length+1),pass);
  System.out.println("Portable password backup: roundtrip, wrong password, tamper, truncation and appended data rejected");
 }
 static void reject(byte[] b,char[] pass)throws Exception{
  try{PortableBackup.read(new ByteArrayInputStream(b),pass,(p,l)->{});throw new AssertionError("Invalid backup accepted");}
  catch(IOException expected){}
 }
}
