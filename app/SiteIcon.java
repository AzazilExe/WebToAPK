package com.webtoapk;
import android.app.Activity;
import android.graphics.*;
import android.util.Base64;
import android.webkit.*;
import java.io.*;
import java.net.URI;
import org.json.*;
import java.util.concurrent.*;
import javax.net.ssl.HttpsURLConnection;
@SuppressWarnings({"rawtypes","unchecked"})
final class SiteIcon extends WebViewClient implements Runnable,ValueCallback{
	private Activity owner;
	private String src;
	public void onReceiveValue(Object value){
		result=(String)value;
		ready.countDown();
	}
	static boolean valid(URI u){
		int port=u.getPort();
		return "https".equalsIgnoreCase(u.getScheme())&&u.getHost()!=null&&
			u.getUserInfo()==null&&port!=0&&port<=65535;
	}
	static URI address(String text){
		return URI.create(text.matches("(?i)^[a-z][a-z0-9+.-]*://.*")
			?text.replaceFirst("(?i)^https?:","https:"):"https://"+text.replaceFirst("^//",""));
	}
	static byte[] load(Activity app,URI source)throws Exception{
		URI fallback=source.resolve("/favicon.ico"),icon=null;
		try{
			byte[] html=read(source,2<<20,0);
			SiteIcon page=new SiteIcon();
			page.render(app,html,source);
			icon=URI.create((String)new JSONTokener(page.result).nextValue());
			if(valid(icon)&&!icon.equals(source))return fetch(app,icon);
		}catch(Exception e){
			if(fallback.equals(icon)||e instanceof InterruptedException)throw e;
		}
		return fetch(app,fallback);
	}
	static byte[] fetch(Activity app,URI url)throws Exception{
		return new SiteIcon().png(app,read(url,5<<20,4));
	}
	static byte[] read(URI uri,int limit,int redirects)throws IOException{
		for(;;){
			if(!valid(uri))throw new IOException("Invalid HTTPS URL");
			HttpsURLConnection c=(HttpsURLConnection)uri.toURL().openConnection();
			try{
				c.setInstanceFollowRedirects(false);
				c.setConnectTimeout(10000);
				c.setReadTimeout(12000);
				int code=c.getResponseCode();
				if(code==200)return bytes(c.getInputStream(),limit);
				String next=c.getHeaderField("Location");
				if(redirects--==0||next==null||!(code>=301&&code<=303||code==307||code==308))
					throw new IOException("HTTP "+code+" • "+uri.getHost());
				uri=uri.resolve(next);
			}finally{c.disconnect();}
		}
	}
	static byte[] bytes(InputStream in,int limit)throws IOException{
		if(in==null)throw new IOException("Cannot read file");
		try{
			ByteArrayOutputStream out=new ByteArrayOutputStream();
			byte[] buf=new byte[8192];
			for(int n; (n=in.read(buf))!=-1;){
				if(out.size()+n>limit)throw new IOException("Response too large");
				out.write(buf,0,n);
			}
			return out.toByteArray();
		}finally{in.close();}
	}
	static final String parser=
		"((x,y)=>{"+
		"let t=document.createElement('template'),d=t.content,q=s=>d.querySelector(s),z='',n=-1,"+
		"a=Uint8Array.from(atob(x),c=>c.charCodeAt(0));"+
		"t.innerHTML=new TextDecoder().decode(a);"+
		"try{let e=q('meta[charset]');if(e)t.innerHTML=new TextDecoder(e.getAttribute('charset')).decode(a)}catch{}"+
		"let b=q('base[href]');if(b)try{y=new URL(b.getAttribute('href'),y)}catch{}"+
		"for(let l of d.querySelectorAll('link[href][rel]')){"+
		"let h=l.getAttribute('href').trim();"+
		"if(!h||l.closest('noscript')||! /^(shortcut\\s+)?icon$/i.test(l.rel.trim()))continue;"+
		"let u;try{u=new URL(h,y)}catch{continue}"+
		"if(u.protocol!='https:'||u.username||u.password||u.port=='0')continue;"+
		"if(!z)z=u.href;"+
		"for(let s of l.sizes){if(/^any$/i.test(s))return u.href;"+
		"let m=/^([1-9]\\d{0,5})x([1-9]\\d{0,5})$/i.exec(s);"+
		"if(m&&m[1]*m[2]>n){n=m[1]*m[2];z=u.href}}}return z})";
	Bitmap image;
	byte[] png(Activity app,byte[] data)throws Exception{
		image=Bitmap.createBitmap(432,432,Bitmap.Config.ARGB_8888);
		if(data.length<524288&&new String(data,0,Math.min(1024,data.length),"UTF-8").contains("<svg"))
			render(app,data,null);
		else draw(data);
		int[] pixels=new int[432*432];
		image.getPixels(pixels,0,432,0,0,432,432);
		for(int pixel:pixels){
			if((pixel>>>24)==0) continue;
			ByteArrayOutputStream out=new ByteArrayOutputStream();
			if(!image.compress(Bitmap.CompressFormat.PNG,100,out))throw new IOException("Icon encoding failed");
			return out.toByteArray();
		}
		throw new IOException("Empty icon");
	}
	private void draw(byte[] data)throws IOException{
		BitmapFactory.Options opt=new BitmapFactory.Options();
		opt.inJustDecodeBounds=true;
		BitmapFactory.decodeByteArray(data,0,data.length,opt);
		int side=Math.max(opt.outWidth,opt.outHeight);
		opt.inJustDecodeBounds=false;
		opt.inSampleSize=Integer.highestOneBit(Math.max(1,side/432));
		Bitmap img=side>0&&side<=8192?BitmapFactory.decodeByteArray(data,0,data.length,opt):null;
		if(img==null)throw new IOException("Unsupported icon");
		float scale=216f/Math.max(img.getWidth(),img.getHeight());
		float x=img.getWidth()*scale,y=img.getHeight()*scale;
		new Canvas(image).drawBitmap(img,null,new RectF(216-x,216-y,216+x,216+y),new Paint(Paint.FILTER_BITMAP_FLAG));
	}
	// Only the local parser runs. Website markup stays in an inert template.
	String script,result;
	final CountDownLatch ready=new CountDownLatch(1);
	private WebView web;
	@Override public void onPageFinished(WebView view,String url){
		if(web==null||ready.getCount()==0) return;
		if(script!=null)view.evaluateJavascript(script,this);
		else{view.draw(new Canvas(image));ready.countDown();}
	}
	private void render(Activity app,byte[] data,URI source)throws Exception{
		owner=app;
		src=Base64.encodeToString(data,Base64.NO_WRAP);
		if(source!=null)script=parser+"(\""+src+"\","+JSONObject.quote(source.toASCIIString())+")";
		app.runOnUiThread(this);
		try{
			if(!ready.await(5,TimeUnit.SECONDS))throw new IOException("Icon timeout");
		}finally{
			app.runOnUiThread(this);
		}
	}
	public void run(){
		if(owner==null){
			if(web!=null)web.destroy();
			web=null;
			return;
		}
		try{
			web=new WebView(owner.getApplicationContext());
			WebSettings s=web.getSettings();
			s.setBlockNetworkLoads(true);
			s.setAllowFileAccess(false);
			s.setAllowContentAccess(false);
			web.setWebViewClient(this);
			if(script!=null){
				s.setJavaScriptEnabled(true);
				web.loadUrl("about:blank");
				return;
			}
			web.setBackgroundColor(0);
			web.setLayerType(WebView.LAYER_TYPE_SOFTWARE,null);
			web.setInitialScale(100);
			int spec=WebView.MeasureSpec.EXACTLY|432;
			web.measure(spec,spec);
			web.layout(0,0,432,432);
			web.loadDataWithBaseURL(null,"<body style='margin:0'><img width=432 height=432 src='data:image/svg+xml;base64,"
				+src+"'>","text/html","UTF-8",null);
		}catch(RuntimeException e){ready.countDown();}finally{owner=null;}
	}
}
