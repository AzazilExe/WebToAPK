package com.webtoapk;
import java.io.*;
import java.nio.*;
import static java.nio.charset.StandardCharsets.UTF_16LE;
import java.security.*;
import java.security.cert.Certificate;
import java.util.zip.*;
final class Apk{
	// R8 35.0.0 puts class_data and the map after string_data.
	static byte[] dex(byte[] src,String url)throws Exception{
		ByteBuffer in=buffer(src);
		int map=Assets.MAP,last=Assets.LAST,p=Assets.URL;
		int start=Assets.STRINGS,end=Assets.END;
		int n=url.length(),delta=n-11+(n<128?0:n<16384?1:2);
		int shift=(delta+3)&~3;
		byte[] data=new byte[src.length+shift];
		ByteBuffer out=buffer(data);
		out.put(src,0,p);
		while(n>=128){out.put((byte)(n|128));n>>>=7;}
		out.put((byte)n).put(url.getBytes("US-ASCII"));
		out.put(src,p+12,map-p-12);
		out.position(map+shift);
		out.put(src,map,src.length-map);
		out.putInt(32,data.length).putInt(52,map+shift).putInt(104,in.getInt(104)+shift);
		out.putInt(last+shift,map+shift).putInt(last+shift-12,in.getInt(last-12)+delta);
		for(int i=start;i<end;i+=4)out.putInt(i,in.getInt(i)+delta);
		for(int i=Assets.CLASSES+24,count=Assets.COUNT;count-->0;i+=32)
			out.putInt(i,in.getInt(i)+delta);
		MessageDigest hash=MessageDigest.getInstance("SHA-1");
		hash.update(data,32,data.length-32);
		out.position(12);
		out.put(hash.digest());
		Adler32 sum=new Adler32();
		sum.update(data,12,data.length-12);
		out.putInt(8,(int)sum.getValue());
		return data;
	}
	static ByteBuffer buffer(byte[] data){
		return ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN);
	}
	static String packageId(java.net.URI uri){
		String host=uri.getHost().toLowerCase(java.util.Locale.ROOT);
		String id=host.replaceAll("[^a-z0-9.]","_").replaceAll("(^|[.])(?=[^a-z])","$1w");
		if(!id.contains(".")) id="web."+id;
		if(id.length()>127)throw new IllegalArgumentException("Domain too long");
		return id;
	}
	static byte[] resources(byte[] table,String id){
		ByteBuffer b=buffer(table);
		b.position(Assets.ID);
		b.put(java.util.Arrays.copyOf(id.getBytes(UTF_16LE),256));
		return table;
	}
	// Copy the pre-encoded pool and replace only the two variable strings.
	static byte[] manifest(byte[] xml,String name,String id)throws Exception{
		ByteBuffer in=buffer(xml);
		int start=Assets.POOL,end=Assets.TAIL;
		ByteBuffer out=buffer(new byte[xml.length+384]);
		out.put(xml,0,start);
		for(int i=36;i<start;i+=4){
			int p=start+in.getInt(i);
			out.putInt(i,out.position()-start);
			if(i==Assets.NAME||i==Assets.PACKAGE){
				String s=i==Assets.NAME?name:id;
				byte[] data=s.getBytes("UTF-8");
				out.put((byte)s.length());
				if(data.length>=128)out.put((byte)128);
				out.put((byte)data.length).put(data).put((byte)0);
			}else out.put(xml,p,xml[p]+3);
		}
		out.position((out.position()+3)&~3);
		out.putInt(12,out.position()-8);
		out.put(xml,end,xml.length-end);
		out.putInt(4,out.position());
		return java.util.Arrays.copyOf(out.array(),out.position());
	}
	static byte[] join(byte[]... parts){
		ByteArrayOutputStream out=new ByteArrayOutputStream();
		for(byte[] part:parts) out.write(part,0,part.length);
		return out.toByteArray();
	}
	static byte[] le32(int n){return buffer(new byte[4]).putInt(n).array();}
	static byte[] le64(int n){return buffer(new byte[8]).putInt(n).array();}
	static byte[] field(byte[] b){return join(le32(b.length),b);}
	static byte[] record(byte[] value){
		return field(field(join(le32(0x0103),field(value))));
	}
	// APK v2, one chunk per section.
	static byte[] build(byte[] xml,byte[] dex,byte[] table,byte[] fg,byte[] bg,byte[] launcher,PrivateKey key,Certificate cert)throws Exception{
		ByteArrayOutputStream out=new ByteArrayOutputStream();
		try(ZipOutputStream z=new ZipOutputStream(out)){
			byte[][] parts={table,bg,launcher,xml,dex,fg};
			String[] names={"resources.arsc","res/c.png","res/a.xml","AndroidManifest.xml","classes.dex","res/b.png"};
			for(int i=0;i<parts.length;i++){
				byte[] data=parts[i];
				String path=names[i];
				ZipEntry item=new ZipEntry(path);
				item.setTime(946684800000L);
				item.setMethod(ZipEntry.STORED);
				item.setSize(data.length);
				CRC32 crc=new CRC32();
				crc.update(data);
				item.setCrc(crc.getValue());
				// Align each payload after the ASCII ZIP header.
				int pad=(-(out.size()+30+path.length()))&3;
				if(pad!=0) item.setExtra(buffer(new byte[4+pad]).putInt(0x4157|(pad<<16)).array());
				z.putNextEntry(item);
				z.write(data);
			}
		}
		byte[] zip=out.toByteArray();
		ByteBuffer buf=buffer(zip);
		int eocd=zip.length-22,cd=buf.getInt(eocd+16);
		if(zip.length>=1048576||buf.getInt(eocd)!=0x06054b50)
			throw new IOException("Unexpected ZIP format");
		int pos=0;
		MessageDigest sha=MessageDigest.getInstance("SHA-256");
		byte[] hashes=join(new byte[]{0x5a},le32(3));
		for(int end:new int[]{cd,eocd,zip.length}){
			int len=end-pos;
			sha.update((byte)0xa5);
			sha.update(le32(len));
			sha.update(zip,pos,len);
			pos=end;
			hashes=join(hashes,sha.digest());
		}
		byte[] data=join(record(sha.digest(hashes)),field(field(cert.getEncoded())),le32(0));
		Signature rsa=Signature.getInstance("SHA256withRSA");
		rsa.initSign(key);
		rsa.update(data);
		byte[] signer=join(field(data),record(rsa.sign()),field(cert.getPublicKey().getEncoded()));
		byte[] pair=join(le32(0x7109871a),field(field(signer)));
		byte[] size=le64(pair.length+32);
		byte[] block=join(size,le64(pair.length),pair,size,"APK Sig Block 42".getBytes("US-ASCII"));
		buf.putInt(eocd+16,cd+block.length);
		return buffer(new byte[zip.length+block.length])
			.put(zip,0,cd).put(block).put(zip,cd,zip.length-cd).array();
	}
}
