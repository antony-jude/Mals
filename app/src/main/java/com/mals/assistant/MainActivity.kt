package com.mals.assistant
import android.Manifest
import android.app.Activity
import android.provider.AlarmClock
import android.content.*
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.*
import android.provider.Settings
import android.speech.*
import android.speech.tts.*
import android.view.Gravity
import android.view.WindowInsets
import android.widget.*
import java.text.DateFormat
import java.util.*

class MainActivity : Activity() {
    private lateinit var orb:OrbView
    private lateinit var output:TextView
    private lateinit var entry:EditText
    private var recognizer:SpeechRecognizer?=null
    private var tts:TextToSpeech?=null
    private var ready=false
    private val prefs by lazy { getSharedPreferences("memory",MODE_PRIVATE) }
    private var autoTalk=false
    override fun onCreate(savedInstanceState:Bundle?) {
        super.onCreate(savedInstanceState)
        val root=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL; gravity=Gravity.CENTER_HORIZONTAL; setPadding(dp(22),dp(24),dp(22),dp(24)); setBackgroundColor(Color.rgb(7,15,30)) }
        fun text(s:String,sp:Float)=TextView(this).apply { text=s; textSize=sp; setTextColor(Color.WHITE); gravity=Gravity.CENTER }
        fun button(s:String,action:()->Unit) { root.addView(Button(this).apply { text=s; setOnClickListener { action() } },LinearLayout.LayoutParams(-1,-2)) }
        root.addView(text("MALS",30f)); root.addView(text("Your pocket companion",14f))
        orb=OrbView(this); root.addView(orb,LinearLayout.LayoutParams(dp(190),dp(190)))
        output=text("Hi! I'm Mals. Tap to talk or type a command.",17f); root.addView(output,LinearLayout.LayoutParams(-1,-2))
        entry=EditText(this).apply { hint="Talk to Mals…"; setSingleLine(true); setTextColor(Color.WHITE); setHintTextColor(Color.LTGRAY) }; root.addView(entry,LinearLayout.LayoutParams(-1,-2))
        button("Send") { val q=entry.text.toString().trim(); if(q.isNotEmpty()){ entry.text.clear(); command(q) } }
        button("Tap to talk") { listen() }; orb.setOnClickListener { listen() }; orb.contentDescription="Tap Mals to talk"
        button("Enable floating orb") { if(!Settings.canDrawOverlays(this)) startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,Uri.parse("package:$packageName"))) else if(Build.VERSION.SDK_INT>=33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED) { requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS),2) } else startOrb() }
        button("Hide floating orb") { stopService(Intent(this,OrbService::class.java)) }
        button("Forget saved memory") { prefs.edit().clear().apply(); reply("I've cleared my saved notes.") }
        root.addView(text("Voice depends on your installed Android speech engine. No always-on recording.",12f))
        val scroll=ScrollView(this).apply { addView(root) }
        scroll.setOnApplyWindowInsetsListener { v, ins -> if(Build.VERSION.SDK_INT>=30){ val i=ins.getInsets(WindowInsets.Type.systemBars()); v.setPadding(i.left,i.top,i.right,i.bottom) }; ins }
        setContentView(scroll)
        tts=TextToSpeech(this) { status -> if(status==TextToSpeech.SUCCESS){ ready=true; tts?.language=Locale.US; tts?.setPitch(1.14f); tts?.setSpeechRate(.94f); val v=tts?.voices?.firstOrNull { it.locale.language=="en" && !it.isNetworkConnectionRequired && it.name.contains("female",true) }; if(v!=null) tts?.voice=v; tts?.setOnUtteranceProgressListener(object:UtteranceProgressListener(){ override fun onStart(id:String?) { runOnUiThread{orb.state="speaking"} }; override fun onDone(id:String?) { runOnUiThread{orb.state="idle"} }; @Deprecated("Deprecated") override fun onError(id:String?) { runOnUiThread{orb.state="idle"} } }) } }
    }
    private fun startOrb(){ try { startForegroundService(Intent(this,OrbService::class.java)); output.text="Mals is floating!" } catch(e:Exception){output.text="Could not start overlay."} }
    override fun onResume(){ super.onResume(); if(autoTalk){ autoTalk=false; orb.post { listen() } } }
    override fun onNewIntent(intent:Intent){ super.onNewIntent(intent); setIntent(intent); if(intent.getBooleanExtra("talk",false)){ intent.removeExtra("talk"); orb.post { listen() } } }
    override fun onStart(){super.onStart(); if(intent.getBooleanExtra("talk",false)){autoTalk=true; intent.removeExtra("talk")}}
    private fun dp(v:Int)=(v*resources.displayMetrics.density).toInt()
    private fun reply(s:String){ output.text=s; orb.state="idle"; if(ready) tts?.speak(s,TextToSpeech.QUEUE_FLUSH,null,"mals") }
    private fun listen(){
        if(checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED){ requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO),1); return }
        if(!SpeechRecognizer.isRecognitionAvailable(this)){ reply("Speech recognition isn't available. You can type instead."); return }
        tts?.stop(); recognizer?.destroy(); recognizer=SpeechRecognizer.createSpeechRecognizer(this)
        recognizer?.setRecognitionListener(object:RecognitionListener {
            override fun onReadyForSpeech(p:Bundle?) { orb.state="listening"; output.text="Listening…" }
            override fun onBeginningOfSpeech(){}; override fun onRmsChanged(r:Float){}; override fun onBufferReceived(b:ByteArray?){}; override fun onEndOfSpeech(){orb.state="thinking"}; override fun onError(e:Int){orb.state="idle"; output.text="I couldn't hear that. Try again or type."}; override fun onResults(b:Bundle?){ val s=b?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull(); if(s!=null)command(s) else reply("Try again?") }; override fun onPartialResults(b:Bundle?){}; override fun onEvent(e:Int,b:Bundle?){}
        })
        try { recognizer?.startListening(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM).putExtra(RecognizerIntent.EXTRA_LANGUAGE,"en-IN").putExtra(RecognizerIntent.EXTRA_MAX_RESULTS,1)) } catch(_:Exception){reply("Voice input could not start.")}
    }
    override fun onRequestPermissionsResult(requestCode:Int,permissions:Array<out String>,grantResults:IntArray){super.onRequestPermissionsResult(requestCode,permissions,grantResults); if(requestCode==1 && grantResults.firstOrNull()==PackageManager.PERMISSION_GRANTED) listen(); if(requestCode==2 && grantResults.firstOrNull()==PackageManager.PERMISSION_GRANTED) startOrb() }
    private fun command(raw:String){
        orb.state="thinking"; val q=raw.trim().lowercase(Locale.ROOT).removePrefix("hey mals ").removePrefix("mals, ").removePrefix("mals ")
        when {
            q.startsWith("remember ") -> { val old=prefs.getString("notes","").orEmpty(); val note=q.removePrefix("remember ").take(1000); prefs.edit().putString("notes",(old+"\n"+note).trim().takeLast(12000)).apply(); reply("I'll keep that in my local notes.") }
            q.contains("what do you remember") || q=="my notes" -> reply(prefs.getString("notes","").orEmpty().ifBlank { "I haven't saved any notes yet." })
            q.startsWith("open ") -> openApp(q.removePrefix("open ").trim().trimEnd('.','?'))
            q.contains("battery") -> { val b=getSystemService(BatteryManager::class.java).getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY); reply(if(b in 0..100) "Your battery is at $b percent." else "Battery level is unavailable.") }
            q.contains("time") && !q.contains("timer") -> reply("It's ${DateFormat.getTimeInstance(DateFormat.SHORT).format(Date())}.")
            q.contains("date") || q=="what day is it" -> reply("Today is ${DateFormat.getDateInstance(DateFormat.FULL).format(Date())}.")
            q.contains("5g") || q.contains("4g") -> openApp("netswitch")
            q.startsWith("timer ") || q.startsWith("set timer ") -> { val minutes=Regex("\\d+").find(q)?.value?.toIntOrNull(); if(minutes==null || minutes !in 1..180) reply("Say timer followed by minutes, from one to 180.") else try{ startActivity(Intent(AlarmClock.ACTION_SET_TIMER).putExtra(AlarmClock.EXTRA_LENGTH,minutes*60).putExtra(AlarmClock.EXTRA_MESSAGE,"Mals timer")); reply("Opening the clock for a $minutes minute timer.") }catch(_:Exception){reply("No compatible clock app found.")} }
            q=="hi" || q=="hello" || q=="hey" -> reply("Hey! Mals here. What can I do for you?")
            else -> reply("I'm still learning! Try open YouTube, battery, time, timer 5, or remember something. Full AI conversation is not enabled in this version.")
        }
    }
    private fun openApp(name:String){
        if(name.isBlank()){reply("Which app should I open?");return}
        val apps=packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER),0)
        val matches=apps.filter { it.loadLabel(packageManager).toString().equals(name,true) }
        val match=matches.singleOrNull() ?: apps.filter { it.loadLabel(packageManager).toString().contains(name,true) }.singleOrNull()
        if(match==null){reply("I couldn't find a unique app named $name.");return}
        val launch=packageManager.getLaunchIntentForPackage(match.activityInfo.packageName)
        if(launch==null){reply("I couldn't open $name.");return}
        try { reply("Opening ${match.loadLabel(packageManager)}."); startActivity(launch) } catch(_:Exception){reply("I couldn't open that app.")}
    }
    override fun onPause(){recognizer?.cancel(); orb.state="idle"; super.onPause()}
    override fun onDestroy(){ recognizer?.destroy(); tts?.stop(); tts?.shutdown(); super.onDestroy() }
}
