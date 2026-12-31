package w;
import android.app.Activity;
import android.net.Uri;
import android.view.*;
import android.webkit.*;
import android.webkit.WebChromeClient.CustomViewCallback;
@SuppressWarnings({"deprecation","rawtypes","unchecked"})
public class A extends Activity implements Runnable,ValueCallback{
 WebView w;
 View f;
 ViewGroup screen;
 int orientation;
 CustomViewCallback c,checking;
 int tries;
 static final String page=
  "{let g=getComputedStyle,d=document,w=window,p,m=Math;"+
  "H:for(let h of d.querySelectorAll('h1,h2,h3,[role=heading],.section-title,.widget-title')){"+
  "let s=g(h);"+
  "if(h.offsetWidth<innerWidth*.75||s.textAlign!=\"center\"||s.color!=\"rgb(255, 255, 255)\")continue;"+
  "for(let n=h;n;n=n.parentElement){"+
  "let b=g(n),c=b.backgroundColor;"+
  "if(b.backgroundImage!=\"none\")continue H;"+
  "if(c==\"rgba(0, 0, 0, 0)\")continue;"+
  "if(/^rgb\\(/.test(c)&&m.min(...c.match(/\\d+/g))>=225)break;continue H}"+
  "h.style.setProperty(\"background-color\",\"#5b6c9c\",\"important\")}"+
  "if(!w.__wtaPull){w.__wtaPull=1;"+
  "for(let k of [\"start\",\"move\",\"end\",\"cancel\"])addEventListener(\"touch\"+k,e=>{"+
  "let a=e.touches,q=a?.[0],b=k[0];if(scrollY>0||d.fullscreenElement||d.webkitFullscreenElement)p=0;else "+
  "if(b==\"s\")p=a.length==1&&q;"+
  "else if(p){"+
  "let y=(q||e.changedTouches?.[0])?.clientY-p.clientY;"+
  "if(b==\"e\"&&!q&&!e.defaultPrevented&&y>=96)location.reload();"+
  "if(b!=\"m\"||a.length!=1||y< -8||m.abs(q.clientX-p.clientX)>m.max(12,y))p=0}"+
  "},{passive:!0})"+
  "}}";
 static final String video=
  "{let d=document,e=d.fullscreenElement||d.webkitFullscreenElement;"+
  "for(let t;t=e?.shadowRoot?.fullscreenElement;)e=t;"+
  "let i=\"iframe\",a=e||d.activeElement,f=a?.matches(i)?a:e?.querySelector(i),p=(r,s,t=\"video\",l=r?.matches?.(t)?[r]:r&&[...r.querySelectorAll(t)])=>"+
  "l&&(l.find(x=>!x.paused&&!x.ended)||(s||e&&l.length==1)&&l[0]),"+
  "v=p(e||d)||p(f?.contentDocument,1),"+
  "t=parseFloat,w=v?v.videoWidth:t(f?.width),h=v?v.videoHeight:t(f?.height),b=w*10>h*11;"+
  "v?w&&h?b:null:f?!w||!h||/%/.test(f.width+f.height)||b:e?0:null}";
 public void onBackPressed(){
  if(f==null){
   if(w.canGoBack())w.goBack();else finish();
   return;
  }
  View old=f;
  CustomViewCallback cb=c;
  c=null;
  f=null;
  old.removeCallbacks(this);
  screen.removeView(old);
  screen.setSystemUiVisibility(0);
  setRequestedOrientation(orientation);
  cb.onCustomViewHidden();
 }
 public void onCreate(android.os.Bundle b){
  super.onCreate(b);
  final String u="https://abc";
  Window win=getWindow();
  screen=(ViewGroup)win.getDecorView();
  win.setStatusBarColor(0xff000000);
  win.setNavigationBarColor(0xff000000);
  w=new WebView(this);
  setContentView(w);
  WebSettings s=w.getSettings();
  s.setJavaScriptEnabled(true);
  s.setDomStorageEnabled(true);
  s.setBuiltInZoomControls(true);
  s.setDisplayZoomControls(false);
  s.setUseWideViewPort(true);
  s.setLoadWithOverviewMode(true);
  w.setWebViewClient(new WebViewClient(){

   public void onPageFinished(WebView v,String url){v.evaluateJavascript(page,null);}
   public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest r){
    if(!r.isForMainFrame())return false;
    Uri home=Uri.parse(u),a=r.getUrl();
    int x=a.getPort(),y=home.getPort();
    return !home.getScheme().equalsIgnoreCase(a.getScheme())||a.getUserInfo()!=null||
      !home.getHost().equalsIgnoreCase(a.getHost())||(x<0?443:x)!=(y<0?443:y);
   }
   public WebResourceResponse shouldInterceptRequest(WebView v,WebResourceRequest r){
    return shouldOverrideUrlLoading(v,r)?new WebResourceResponse(null,null,null):null;
   }
  });
  w.setWebChromeClient(new WebChromeClient(){
   public void onShowCustomView(View v,CustomViewCallback k){
    if(f!=null){k.onCustomViewHidden();return;}
    c=k;
    f=v;
    orientation=getRequestedOrientation();
    screen.addView(v,-1,-1);
    v.setBackgroundColor(0xff000000);
    screen.setSystemUiVisibility(5894);
    tries=0;
    if(checking==null)v.postDelayed(A.this,80);
   }
   public void onHideCustomView(){if(f!=null)onBackPressed();}
  });
  w.loadUrl(u);
 }
 public void run(){
  checking=c;
  if(c!=null)w.evaluateJavascript(video,this);
 }
 public void onReceiveValue(Object result){
  String r=(String)result;
  CustomViewCallback old=checking;
  checking=null;
  if(f==null)return;
  if(old==c){
   boolean wide="true".equalsIgnoreCase(r);
   if(wide||"false".equalsIgnoreCase(r)){setRequestedOrientation(wide?6:1);return;}
   if(++tries>=15){if("0".equalsIgnoreCase(r))onBackPressed();return;}
  }
  f.postDelayed(this,150);
 }
 public void onWindowFocusChanged(boolean focus){
  super.onWindowFocusChanged(focus);
  if(focus&&f!=null)screen.setSystemUiVisibility(5894);
 }
}
