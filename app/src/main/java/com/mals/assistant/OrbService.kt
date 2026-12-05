package com.mals.assistant
import android.app.*
import android.content.*
import android.graphics.PixelFormat
import android.os.*
import android.provider.Settings
import android.view.*
import kotlin.math.abs

class OrbService : Service() {
    private var orb: OrbView? = null
    private lateinit var wm: WindowManager
    override fun onBind(intent: Intent?): IBinder? = null
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if(intent?.action == "stop" || !Settings.canDrawOverlays(this)) { stopSelf(); return START_NOT_STICKY }
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("mals", "Mals floating companion", NotificationManager.IMPORTANCE_LOW))
        val open = PendingIntent.getActivity(this, 1, Intent(this,MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val stop = PendingIntent.getService(this,2,Intent(this,OrbService::class.java).setAction("stop"),PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val lockEnabled=getSharedPreferences("ai_settings",MODE_PRIVATE).getBoolean("lockControls",false)
        val lock=PendingIntent.getActivity(this,3,Intent(this,LockActivity::class.java),PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val builder = Notification.Builder(this,"mals").setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle("Mals is here").setContentText("Tap the orb to talk, or stop it here.").setContentIntent(open).addAction(Notification.Action.Builder(android.R.drawable.ic_menu_close_clear_cancel,"Stop",stop).build()).setOngoing(true).setVisibility(if(lockEnabled) Notification.VISIBILITY_PUBLIC else Notification.VISIBILITY_PRIVATE)
        if(lockEnabled) {
            builder.setContentIntent(lock).addAction(Notification.Action.Builder(android.R.drawable.ic_dialog_info,"Lock controls",lock).build())
        }
        startForeground(1,builder.build())
        if(orb == null) {
            wm = getSystemService(WINDOW_SERVICE) as WindowManager
            val size = (100 * resources.displayMetrics.density).toInt()
            val p = WindowManager.LayoutParams(size,size,WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,PixelFormat.TRANSLUCENT).apply { gravity=Gravity.TOP or Gravity.LEFT; x=resources.displayMetrics.widthPixels-size; y=250 }
            val v = OrbView(this).apply { contentDescription="Mals, tap to talk or drag" }
            var sx=0f; var sy=0f; var ox=0; var oy=0
            v.setOnClickListener { try { startActivity(Intent(this,MainActivity::class.java).putExtra("talk",true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)) } catch(_:Exception){} }
            v.setOnTouchListener { _, e -> when(e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { sx=e.rawX; sy=e.rawY; ox=p.x; oy=p.y; true }
                MotionEvent.ACTION_MOVE -> { p.x=(ox+e.rawX-sx).toInt().coerceIn(0,(resources.displayMetrics.widthPixels-size).coerceAtLeast(0)); p.y=(oy+e.rawY-sy).toInt().coerceIn(0,(resources.displayMetrics.heightPixels-size).coerceAtLeast(0)); wm.updateViewLayout(v,p); true }
                MotionEvent.ACTION_UP -> { if(abs(e.rawX-sx)+abs(e.rawY-sy)<15*resources.displayMetrics.density) v.performClick(); true }
                else -> true
            } }
            try { wm.addView(v,p); orb=v } catch(e:Exception) { stopSelf() }
        }
        return START_NOT_STICKY
    }
    override fun onDestroy() { orb?.let { try { wm.removeView(it) } catch(_:Exception){} }; orb=null; super.onDestroy() }
}
