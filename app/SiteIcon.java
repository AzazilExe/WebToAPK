package com.webtoapk;
import android.app.Activity;
import android.graphics.*;
import android.util.Base64;
import android.view.View.MeasureSpec;
import android.webkit.*;
import java.io.*;
import java.net.URI;
import java.util.regex.*;
import java.util.concurrent.*;
import javax.net.ssl.HttpsURLConnection;
import org.jsoup.Jsoup;
import org.jsoup.nodes.*;
final class SiteIcon extends WebViewClient{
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
			icon=from(Jsoup.parse(new ByteArrayInputStream(html),null,source.toString()));
			if(!icon.equals(source))return fetch(app,icon);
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
	static URI from(Document page)throws IOException{
		Pattern sizes=Pattern.compile("(?i)(?<!\\S)(any|([1-9]\\d{0,5})x([1-9]\\d{0,5}))(?!\\S)");
		URI best=null;
		long max=0;
		for(Element link:page.select("link[rel~=(?i)^\\s*(shortcut\\s+)?icon\\s*$]:not(template link, noscript link)")){
			if(link.attr("href").trim().isEmpty()) continue;
			URI icon;
			try{icon=URI.create(link.absUrl("href"));}
			catch(IllegalArgumentException e){continue;}
			if(!valid(icon)) continue;
			Matcher m=sizes.matcher(link.attr("sizes"));
			if(best==null) best=icon;
			while(m.find()){
				if(m.group(2)==null)return icon;
				long area=Long.parseLong(m.group(2))*Long.parseLong(m.group(3));
				if(area>max){max=area; best=icon;}
			}
		}
		if(best==null)throw new IOException("No HTTPS icon");
		return best;
	}
	final Bitmap image=Bitmap.createBitmap(432,432,Bitmap.Config.ARGB_8888);
	byte[] png(Activity app,byte[] data)throws Exception{
		if(data.length<524288&&new String(data,0,Math.min(1024,data.length),"UTF-8").contains("<svg"))
			svg(app,data);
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
		Matrix fit=new Matrix();
		fit.setRectToRect(new RectF(0,0,img.getWidth(),img.getHeight()),
			new RectF(0,0,432,432),Matrix.ScaleToFit.CENTER);
		new Canvas(image).drawBitmap(img,fit,new Paint(Paint.FILTER_BITMAP_FLAG));
	}
	// Isolated SVG renderer.
	final CountDownLatch ready=new CountDownLatch(1);
	private WebView web;
	@Override public void onPageFinished(WebView view,String url){
		if(web==null||ready.getCount()==0) return;
		view.draw(new Canvas(image));
		ready.countDown();
	}
	private void svg(Activity app,byte[] data)throws Exception{
		String src=Base64.encodeToString(data,Base64.NO_WRAP);
		app.runOnUiThread(()->{
			try{
				web=new WebView(app.getApplicationContext());
				WebSettings s=web.getSettings();
				s.setBlockNetworkLoads(true);
				s.setAllowFileAccess(false);
				s.setAllowContentAccess(false);
				web.setBackgroundColor(0);
				web.setLayerType(WebView.LAYER_TYPE_SOFTWARE,null);
				web.setInitialScale(100);
				int spec=MeasureSpec.makeMeasureSpec(432,MeasureSpec.EXACTLY);
				web.measure(spec,spec);
				web.layout(0,0,432,432);
				web.setWebViewClient(this);
				web.loadDataWithBaseURL(null,"<body style='margin:0'><img width=432 height=432 src='data:image/svg+xml;base64,"
					+src+"'>","text/html","UTF-8",null);
			}catch(RuntimeException e){ready.countDown();}
		});
		try{
			if(!ready.await(1800,TimeUnit.MILLISECONDS))throw new IOException("SVG timeout");
		}finally{
			app.runOnUiThread(()->{
				if(web!=null) web.destroy();
				web=null;
			});
		}
	}
}
