package com.hoopr.vehicle;
import com.hoopr.ride.RideFailure;
import java.io.*;
import javax.imageio.ImageIO;
import java.util.concurrent.Semaphore;

/** Decode bounded JPEG/PNG images and write pixels only; never retain EXIF/GPS. */
final class SafeDocumentImages {
 private static final Semaphore DECODERS=new Semaphore(2);
 static byte[] normalize(byte[] data,String type){
  if(!type.equals("image/png")&&!type.equals("image/jpeg"))return data;
  if(!DECODERS.tryAcquire())throw new RideFailure(429,"Document processing is busy. Try again shortly.");
  try(var input=ImageIO.createImageInputStream(new ByteArrayInputStream(data))){
   var readers=ImageIO.getImageReaders(input);if(!readers.hasNext())throw invalid();
   var reader=readers.next();
   try{
    reader.setInput(input,true,true);int width=reader.getWidth(0),height=reader.getHeight(0);
    if(width<1||height<1||width>10000||height>10000||(long)width*height>12000000)throw invalid();
    var pixels=reader.read(0);if(pixels==null)throw invalid();
    var output=new ByteArrayOutputStream();
    if(!ImageIO.write(pixels,type.equals("image/png")?"png":"jpeg",output)||output.size()>2097152)throw invalid();
    return output.toByteArray();
   }finally{reader.dispose();}
  }catch(IOException|IllegalArgumentException malformed){throw invalid();}
  finally{DECODERS.release();}
 }
 private static RideFailure invalid(){return new RideFailure(400,"Choose a complete JPG or PNG up to 12 megapixels and 2 MB.");}
}
