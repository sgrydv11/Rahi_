package com.hoopr.vehicle;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.charset.StandardCharsets;
import javax.imageio.ImageIO;
import com.hoopr.ride.RideFailure;
class SafeDocumentImagesTest {
 @Test void imagePixelsSurviveButAppendedContentIsRemoved() throws Exception {
  var bytes=new ByteArrayOutputStream();ImageIO.write(new BufferedImage(2,3,BufferedImage.TYPE_INT_RGB),"png",bytes);
  bytes.write("<script>GPS-PRIVATE-MARKER</script>".getBytes(StandardCharsets.UTF_8));
  var normalized=SafeDocumentImages.normalize(bytes.toByteArray(),"image/png");
  assertFalse(new String(normalized,StandardCharsets.ISO_8859_1).contains("GPS-PRIVATE-MARKER"));
  var image=ImageIO.read(new ByteArrayInputStream(normalized));assertEquals(2,image.getWidth());assertEquals(3,image.getHeight());
 }
 @Test void fakeHeadersAreRejectedBeforeStorage(){assertThrows(RideFailure.class,()->SafeDocumentImages.normalize(new byte[]{(byte)137,80,78,71,13,10,26,10},"image/png"));}
 @Test void excessiveDimensionsAreRejectedBeforePixelAllocation() throws Exception {
  var bytes=new ByteArrayOutputStream();ImageIO.write(new BufferedImage(2,3,BufferedImage.TYPE_INT_RGB),"png",bytes);byte[] png=bytes.toByteArray();
  png[16]=0;png[17]=0;png[18]=78;png[19]=32;
  assertThrows(RideFailure.class,()->SafeDocumentImages.normalize(png,"image/png"));
 }
}
