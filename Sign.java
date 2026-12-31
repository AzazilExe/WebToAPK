import com.android.apksig.DefaultApkSignerEngine;
import com.android.apksig.util.DataSources;
import java.nio.*;
import java.nio.file.*;
import java.security.*;
import java.security.cert.X509Certificate;
import java.util.List;

// Sign the aligned, comment-free ZIP with Android's v2 and v3 signers.
@SuppressWarnings("deprecation")
class Sign {
 public static void main(String[] args)throws Exception{
  char[] pass="android".toCharArray();
  KeyStore keys=KeyStore.getInstance(Path.of("builder.p12").toFile(),pass);
  var signer=new DefaultApkSignerEngine.SignerConfig.Builder("builder",
   (PrivateKey)keys.getKey("builder",pass),List.of((X509Certificate)keys.getCertificate("builder"))).build();
  byte[] zip=Files.readAllBytes(Path.of(args[0]));
  var b=ByteBuffer.wrap(zip).order(ByteOrder.LITTLE_ENDIAN);
  int end=zip.length-22,cd=b.getInt(end+16);
  if(b.getInt(end)!=0x06054b50||b.getShort(end+20)!=0||b.getInt(cd)!=0x02014b50)
   throw new IllegalArgumentException("Unexpected ZIP");
  try(var engine=new DefaultApkSignerEngine.Builder(List.of(signer),24)
    .setV1SigningEnabled(false).setV2SigningEnabled(true).setV3SigningEnabled(true).build()){
   var request=engine.outputZipSections(DataSources.asDataSource(b.slice(0,cd)),
    DataSources.asDataSource(b.slice(cd,end-cd)),DataSources.asDataSource(b.slice(end,22)));
   byte[] block=request.getApkSigningBlock();
   b.putInt(end+16,cd+block.length);
   try(var out=Files.newOutputStream(Path.of("WebToAPK.apk"))){
    out.write(zip,0,cd);
    out.write(block);
    out.write(zip,cd,zip.length-cd);
   }
   request.done();
   engine.outputDone();
  }
 }
}
