package com.iudi.robloxai;

import android.app.*;
import android.content.*;
import android.graphics.PixelFormat;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;

public class FloatingService extends Service {
    private WindowManager wm;
    private View bubble, panel;
    private WindowManager.LayoutParams bubbleParams, panelParams;
    @Override public void onCreate() {
        super.onCreate();
        if (Build.VERSION.SDK_INT >= 23 && !Settings.canDrawOverlays(this)) { stopSelf(); return; }
        wm = (WindowManager)getSystemService(WINDOW_SERVICE);
        int type = Build.VERSION.SDK_INT >= 26 ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY : WindowManager.LayoutParams.TYPE_PHONE;
        bubbleParams = new WindowManager.LayoutParams(-2,-2,type,WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,PixelFormat.TRANSLUCENT);
        bubbleParams.gravity = Gravity.TOP|Gravity.START; bubbleParams.x=24; bubbleParams.y=220;
        TextView b = new TextView(this); b.setText("✦ IUDI"); b.setTextColor(0xFFFFFFFF); b.setTextSize(14);
        b.setPadding(18,14,18,14); b.setBackground(round(0xFF7027C7)); bubble=b;
        bubble.setOnTouchListener(new View.OnTouchListener() {
            int sx,sy,ox,oy; long down;
            public boolean onTouch(View v, android.view.MotionEvent e) {
                if(e.getAction()==0){sx=(int)e.getRawX();sy=(int)e.getRawY();ox=bubbleParams.x;oy=bubbleParams.y;down=System.currentTimeMillis();return true;}
                if(e.getAction()==2){bubbleParams.x=ox+(int)e.getRawX()-sx;bubbleParams.y=oy+(int)e.getRawY()-sy;wm.updateViewLayout(bubble,bubbleParams);return true;}
                if(e.getAction()==1){if(System.currentTimeMillis()-down<250 && Math.abs(e.getRawX()-sx)<10) showPanel();return true;} return true;
            }
        });
        wm.addView(bubble,bubbleParams);
    }
    private android.graphics.drawable.GradientDrawable round(int color) {
        android.graphics.drawable.GradientDrawable d=new android.graphics.drawable.GradientDrawable();
        d.setColor(color);d.setCornerRadius(28);return d;
    }
    private void showPanel() {
        if(panel!=null){try{wm.removeView(panel);}catch(Exception ignored){} panel=null;return;}
        LinearLayout box=new LinearLayout(this);box.setOrientation(1);box.setPadding(18,14,18,14);box.setBackground(round(0xFF19151F));
        TextView title=new TextView(this);title.setText("IUDI ROBLOX AI");title.setTextColor(0xFFFFFFFF);title.setTextSize(16);
        TextView info=new TextView(this);info.setText("Assistente flutuante ativo. Abra o IUDI para conversar com a IA.");info.setTextColor(0xFFE0D5EA);info.setPadding(0,12,0,12);
        Button open=new Button(this);open.setText("Abrir IUDI");
        Button close=new Button(this);close.setText("Fechar painel");
        box.addView(title);box.addView(info);box.addView(open);box.addView(close);panel=box;
        int type=Build.VERSION.SDK_INT>=26?WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY:WindowManager.LayoutParams.TYPE_PHONE;
        panelParams=new WindowManager.LayoutParams(280,-2,type,WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL|WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,PixelFormat.TRANSLUCENT);
        panelParams.gravity=Gravity.TOP|Gravity.START;panelParams.x=bubbleParams.x;panelParams.y=bubbleParams.y+70;
        wm.addView(panel,panelParams);
        open.setOnClickListener(v->{Intent i=new Intent(this,MainActivity.class);i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);startActivity(i);hidePanel();});
        close.setOnClickListener(v->hidePanel());
    }
    private void hidePanel(){if(panel!=null){try{wm.removeView(panel);}catch(Exception ignored){}panel=null;}}
    @Override public int onStartCommand(Intent i,int flags,int id){return START_STICKY;}
    @Override public void onDestroy(){hidePanel();if(bubble!=null){try{wm.removeView(bubble);}catch(Exception ignored){}}super.onDestroy();}
    @Override public android.os.IBinder onBind(Intent i){return null;}
}
