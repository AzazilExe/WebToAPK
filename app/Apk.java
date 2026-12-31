package app.webtoapk;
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
		int map=in.getInt(52),last=map+12*in.getInt(map);
		if(in.getInt(last)!=map||in.getInt(last-8)!=0x1000||
			in.getInt(last-20)!=0x2000||in.getInt(last-32)!=0x2002)
			throw new IOException("Unexpected DEX layout");
		int start=in.getInt(60),end=start+4*in.getInt(56),p=0;
		for(int i=start;i<end;i+=4){
			int off=in.getInt(i);
			if(src[off]==11&&in.getLong(off+1)==0x2f2f3a7370747468L){p=off;break;}
		}
		if(p==0||!url.startsWith("https://"))throw new IOException("Invalid DEX URL");
		int n=url.length(),delta=n-11+(n>=128?1:0)+(n>=16384?1:0);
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
		for(int i=start;i<end;i+=4)if(in.getInt(i)>p)out.putInt(i,in.getInt(i)+delta);
		for(int i=in.getInt(100)+24,count=in.getInt(96);count-->0;i+=32)
			if(in.getInt(i)!=0)out.putInt(i,in.getInt(i)+delta);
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
	static byte[] resources(byte[] table,String id)throws IOException{
		ByteBuffer b=buffer(table);
		int offset=12+b.getInt(16);
		if(b.getShort(offset)!=0x0200)throw new IOException("Invalid resources");
		b.position(offset+12);
		b.put(java.util.Arrays.copyOf(id.getBytes(UTF_16LE),256));
		return table;
	}
	// Convert the AAPT2 UTF-16 pool to UTF-8 without changing indices.
	static byte[] manifest(byte[] xml,String name,String id)throws Exception{
		ByteBuffer in=buffer(xml);
		int start=8+in.getInt(28),end=8+in.getInt(12);
		if(in.getLong(20)!=0||start!=36+4*in.getInt(16))throw new IOException("Unexpected manifest format");
		ByteBuffer out=buffer(new byte[xml.length+2*(name.length()+id.length())+128]);
		out.put(xml,0,start);
		out.putInt(24,0x100);
		int replaced=0;
		for(int index=36;index<start;index+=4){
			int p=start+in.getInt(index);
			String s=new String(xml,p+2,2*in.getShort(p),UTF_16LE);
			switch(s){
				case "WEB_NAME":s=name; replaced++; break;
				case "app.web.placeholder":s=id; replaced++; break;
			}
			out.putInt(index,out.position()-start);
			byte[] data=s.getBytes("UTF-8");
			if(s.length()>127)throw new IOException("String too long");
			out.put((byte)s.length());
			if(data.length>=128)out.put((byte)(128|(data.length>>8)));
			out.put((byte)data.length).put(data).put((byte)0);
		}
		if(replaced!=2)throw new IOException("Invalid xml");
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
	static byte[] le64(int n){return join(le32(n),le32(0));}
	static byte[] field(byte[] b){return join(le32(b.length),b);}
	static byte[] record(byte[] value){
		return field(field(join(le32(0x0103),field(value))));
	}
	static void add(ZipOutputStream z,int offset,String path,byte[] data)throws IOException{
		ZipEntry item=new ZipEntry(path);
		item.setTime(946684800000L);
		item.setMethod(ZipEntry.STORED);
		item.setSize(data.length);
		CRC32 crc=new CRC32();
		crc.update(data);
		item.setCrc(crc.getValue());
		// Align each payload after the ASCII ZIP header.
		int pad=(-(offset+30+path.length()))&3;
		if(pad!=0) item.setExtra(buffer(new byte[4+pad]).putInt(0x4157|(pad<<16)).array());
		z.putNextEntry(item);
		z.write(data);
		z.closeEntry();
	}
	// APK v2, one chunk per section.
	static byte[] build(byte[] xml,byte[] dex,byte[] table,byte[] fg,byte[] bg,byte[] launcher,PrivateKey key,Certificate cert)throws Exception{
		ByteArrayOutputStream out=new ByteArrayOutputStream();
		try(ZipOutputStream z=new ZipOutputStream(out)){
			add(z,out.size(),"resources.arsc",table);
			add(z,out.size(),"res/b.png",fg);
			add(z,out.size(),"res/c.png",bg);
			add(z,out.size(),"res/a.xml",launcher);
			add(z,out.size(),"AndroidManifest.xml",xml);
			add(z,out.size(),"classes.dex",dex);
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
		return ByteBuffer.allocate(zip.length+block.length)
			.put(zip,0,cd).put(block).put(zip,cd,zip.length-cd).array();
	}
}
