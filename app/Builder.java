package app.webtoapk;
import android.app.Activity;
import android.graphics.Typeface;
import android.content.*;
import android.net.Uri;
import android.os.Bundle;
import android.graphics.drawable.GradientDrawable;
import static android.content.Intent.*;
import android.security.keystore.KeyGenParameterSpec;
import static android.security.keystore.KeyProperties.*;
import android.widget.*;
import static android.text.InputType.*;
import java.io.*;
import java.net.URI;
import java.security.*;
public final class Builder extends Activity{
	private EditText name,url;
	private byte[] pending;
	private LinearLayout form,actions;
	private static final String MIME="application/vnd.android.package-archive";
	@Override protected void onSaveInstanceState(Bundle state){
		super.onSaveInstanceState(state);
		state.putByteArray("apk",pending);
	}
	private static final int BG=0xff1a1b20,BLUE=0xffb8c6ee;
	private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
	private EditText input(int id,String hint,int type){
		EditText e=new EditText(this);
		e.setId(id);
		e.setHint(hint);
		e.setSingleLine();
		e.setInputType(TYPE_CLASS_TEXT|type);
		e.setTextColor(0xffe4e5f0);
		e.setHintTextColor(0xbfe4e5f0);
		e.setTextSize(18);
		e.setTypeface(Typeface.create("sans-serif-medium",1));
		e.setBackgroundTintList(new android.content.res.ColorStateList(
			new int[][]{{android.R.attr.state_focused},{}},new int[]{BLUE,0x80e4e5f0}));
		e.setMinHeight(dp(56));
		LinearLayout.LayoutParams row=new LinearLayout.LayoutParams(-1,-2);
		row.leftMargin=row.rightMargin=-dp(4);
		form.addView(e,row);
		return e;
	}
	private GradientDrawable round(int color,int radius){
		GradientDrawable g=new GradientDrawable();
		g.setColor(color);
		g.setCornerRadius(dp(radius));
		return g;
	}
	private void button(boolean local){
		Button b=new Button(this);
		b.setAllCaps(false);
		b.setText(local?"Choose Icon":"Website Icon");
		b.setTextColor(local?BLUE:0xff3c3d61);
		b.setTypeface(Typeface.create("sans-serif-medium",0));
		b.setTextSize(14);
		b.setLetterSpacing(0);
		b.setStateListAnimator(null);
		GradientDrawable g=round(local?BG:BLUE,24);
		if(local)g.setStroke(dp(1),0xff73757f);
		b.setBackground(g);
		b.setPadding(dp(16),0,dp(16),0);
		b.setOnClickListener(v->start(local,null));
		actions.addView(b,-2,dp(40));
	}
	@Override public void onCreate(Bundle state){
		super.onCreate(state);
		if(state!=null)pending=state.getByteArray("apk");
		ScrollView scroll=new ScrollView(this);
		scroll.setFillViewport(true);
		form=new LinearLayout(this);
		form.setOrientation(LinearLayout.VERTICAL);
		form.setBackground(round(BG,28));
		form.setFocusableInTouchMode(true);
		int pad=dp(24);
		form.setPadding(pad,dp(20),pad,dp(16));
		TextView title=new TextView(this);
		title.setText("WebToAPK");
		title.setTextSize(24);
		title.setTypeface(Typeface.SANS_SERIF);
		title.setLetterSpacing(-0.025f);
		title.setTextColor(0xffe4e5f0);
		title.setPadding(0,0,0,dp(12));
		form.addView(title);
		name=input(1,"Name",TYPE_TEXT_FLAG_CAP_WORDS);
		url=input(2,"URL",TYPE_TEXT_VARIATION_URI);
		actions=new LinearLayout(this);
		actions.setGravity(android.view.Gravity.END);
		actions.setPadding(0,dp(40),0,0);
		button(true);
		actions.addView(new Space(this),dp(8),dp(8));
		button(false);
		actions.measure(0,0);
		int needed=actions.getMeasuredWidth();
		form.addView(actions,-1,-2);
		FrameLayout center=new FrameLayout(this){
			@Override protected void onMeasure(int w,int h){
				int width=MeasureSpec.getSize(w),side=Math.max(dp(16),(width-dp(344))/2);
				actions.setOrientation(width-2*(side+pad)<needed?LinearLayout.VERTICAL:LinearLayout.HORIZONTAL);
				setPadding(side,dp(12),side,dp(12));
				super.onMeasure(w,h);
			}
		};
		center.addView(form,new FrameLayout.LayoutParams(-1,-2,android.view.Gravity.CENTER));
		scroll.addView(center,-1,-2);
		busy(pending!=null);
		setContentView(scroll);
	}
	private void start(boolean pick,Uri local){
		String title=name.getText().toString().trim();
		if(title.isEmpty()||title.length()>80){
			name.requestFocus();
			return;
		}
		URI uri;
		String id;
		try{
			uri=SiteIcon.address(url.getText().toString().trim());
			if(!SiteIcon.valid(uri)||uri.toString().length()>4096)throw new IllegalArgumentException();
			id=Apk.packageId(uri);
			url.setText(uri.toString());
		}catch(Exception e){
			url.requestFocus();
			return;
		}
		if(pick){
			startActivityForResult(document(ACTION_OPEN_DOCUMENT,"image/*"),2);
			return;
		}
		busy(true);
		worker(()->{
			byte[] fg=local==null?SiteIcon.load(this,uri):
				new SiteIcon().png(this,SiteIcon.bytes(getContentResolver().openInputStream(local),16<<20));
			if(closed()) return;
			KeyStore keys=KeyStore.getInstance("AndroidKeyStore");
			keys.load(null);
			if(!keys.containsAlias("web")){
				KeyPairGenerator gen=KeyPairGenerator.getInstance("RSA","AndroidKeyStore");
				gen.initialize(new KeyGenParameterSpec.Builder("web",PURPOSE_SIGN)
					.setKeySize(2048).setDigests(DIGEST_SHA256)
					.setSignaturePaddings(SIGNATURE_PADDING_RSA_PKCS1).build());
				gen.generateKeyPair();
			}
			byte[] apk=Apk.build(Apk.manifest(asset("icon.bin"),title,id),
				Apk.dex(asset("web.bin"),uri.toASCIIString()),Apk.resources(asset("table.bin"),id),fg,asset("bg.png"),
				asset("launcher.bin"),
				(PrivateKey) keys.getKey("web",null),keys.getCertificate("web"));
			String file=title.replace('/','_')+".apk";
			if(android.os.Build.VERSION.SDK_INT>=29) saveDownload(file,apk);
			else runOnUiThread(()->{
				if(closed()) return;
				pending=apk;
				startActivityForResult(document(ACTION_CREATE_DOCUMENT,MIME)
					.putExtra(EXTRA_TITLE,file),1);
			});
		});
	}
	private Intent document(String action,String type){
		return new Intent(action).addCategory(CATEGORY_OPENABLE).setType(type);
	}
	private boolean closed(){return isFinishing()||isDestroyed();}
	interface Task{void run()throws Exception;}
	private void worker(Task task){
		new Thread(()->{
			try{task.run();}
			catch(Exception e){done("Failed • "+e.getMessage());}
		}).start();
	}
	private void busy(boolean active){
		name.setEnabled(!active);
		url.setEnabled(!active);
		for(int i=0;i<actions.getChildCount();i++) actions.getChildAt(i).setEnabled(!active);
		form.setAlpha(active?0.65f:1f);
	}
	private byte[] asset(String path)throws IOException{
		return SiteIcon.bytes(getAssets().open(path),1<<20);
	}
	@Override protected void onActivityResult(int request,int result,Intent data){
		super.onActivityResult(request,result,data);
		Uri file=result==RESULT_OK&&data!=null?data.getData():null;
		if(request==2){
			if(file!=null) start(false,file);
			return;
		}
		if(request!=1)return;
		byte[] apk=pending;
		pending=null;
		if(file==null||apk==null) busy(false);
		else worker(()->{
			write(file,apk);
			done("APK saved");
		});
	}
	private void write(Uri file,byte[] apk)throws IOException{
		try(OutputStream out=getContentResolver().openOutputStream(file)){
			if(out==null)throw new IOException("Cannot write file");
			out.write(apk);
		}
	}
	private void saveDownload(String title,byte[] apk)throws IOException{
		ContentResolver store=getContentResolver();
		ContentValues row=new ContentValues();
		row.put("_display_name",title);
		row.put("mime_type",MIME);
		row.put("is_pending",1);
		Uri file=store.insert(android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI,row);
		if(file==null)throw new IOException("Create failed");
		try{
			write(file,apk);
			row.clear();
			row.put("is_pending",0);
			if(store.update(file,row,null,null)!=1)throw new IOException("Publish failed");
		}catch(IOException|RuntimeException e){
			store.delete(file,null,null);
			throw e;
		}
		done("APK saved to Downloads");
	}
	private void done(String message){
		runOnUiThread(()->{
			busy(false);
			Toast.makeText(this,message,Toast.LENGTH_LONG).show();
		});
	}
}
