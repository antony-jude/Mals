package com.mals.assistant
import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.app.KeyguardManager
import android.text.InputType
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.Executors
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
    private val engine by lazy { HybridEngine(this) }
    private val worker = Executors.newSingleThreadExecutor()
    private val history = mutableListOf<ChatTurn>()
    private var busy = false
    private var generation = 0
    private lateinit var chatStatus: TextView
    private val settings by lazy { getSharedPreferences("ai_settings", MODE_PRIVATE) }
    private var saveHistory = false
    private var speakReplies = true
    override fun onCreate(savedInstanceState:Bundle?) {
        super.onCreate(savedInstanceState)
        val root=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL; gravity=Gravity.CENTER_HORIZONTAL; setPadding(dp(22),dp(24),dp(22),dp(24)); setBackgroundColor(Color.rgb(7,15,30)) }
        fun text(s:String,sp:Float)=TextView(this).apply { text=s; textSize=sp; setTextColor(Color.WHITE); gravity=Gravity.CENTER }
        fun button(s:String,action:()->Unit) { root.addView(Button(this).apply { text=s; setOnClickListener { action() } },LinearLayout.LayoutParams(-1,-2)) }
        root.addView(text("MALS 2.0",30f)); root.addView(text("Hybrid intelligence · Personal companion",14f))
        saveHistory = settings.getBoolean("saveHistory", false)
        speakReplies = settings.getBoolean("speakReplies", true)
        if (saveHistory) restoreHistory()
        chatStatus = text("Local mode", 12f)
        root.addView(chatStatus)
        updateChatStatus()
        orb=OrbView(this); root.addView(orb,LinearLayout.LayoutParams(dp(190),dp(190)))
        output=text("Hi! I'm Mals. Tap to talk or type a command.",17f); root.addView(output,LinearLayout.LayoutParams(-1,-2))
        entry=EditText(this).apply { hint="Talk to Mals…"; setSingleLine(true); setTextColor(Color.WHITE); setHintTextColor(Color.LTGRAY) }; root.addView(entry,LinearLayout.LayoutParams(-1,-2))
        button("Send") { val q=entry.text.toString().trim(); if(q.isNotEmpty()){ entry.text.clear(); command(q) } }
        button("Tap to talk") { listen() }; orb.setOnClickListener { listen() }; orb.contentDescription="Tap Mals to talk"
        button("Enable floating orb") { if(!Settings.canDrawOverlays(this)) startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,Uri.parse("package:$packageName"))) else if(Build.VERSION.SDK_INT>=33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED) { requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS),2) } else startOrb() }
        button("Hide floating orb") { stopService(Intent(this,OrbService::class.java)) }
        button("Offline & lock-screen settings") { showOfflineSettings() }
        button("Flashlight permission") {
            if(checkSelfPermission(Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED)
                requestPermissions(arrayOf(Manifest.permission.CAMERA),3)
            else reply("Flashlight permission is ready.")
        }
        button("AI & privacy settings") { showAISettings() }
        button("Conversation history") { showHistory() }
        button("New conversation") { clearChat(); reply("New conversation started.") }
        button("Forget saved notes") { prefs.edit().clear().apply(); reply("I've cleared my saved notes.") }
        root.addView(text("Phone commands stay local. Cloud chat uses your selected providers. Voice depends on your Android speech engine. No always-on recording.",12f))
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
    private fun reply(s:String){
        output.text=s; orb.state="idle"
        if(ready && speakReplies) {
            if(offlineSpeech()) {
                val voices=tts?.voices.orEmpty().filter { !it.isNetworkConnectionRequired && it.locale.language=="en" }
                val selected=voices.firstOrNull { it.name.contains("female",true) } ?: voices.firstOrNull()
                if(selected==null || tts?.setVoice(selected)!=TextToSpeech.SUCCESS)return
            }
            tts?.speak(s.take(3500),TextToSpeech.QUEUE_FLUSH,null,"mals")
        }
    }
    private fun offlineSpeech() = settings.getBoolean("offlineSpeech",true) || settings.getString("mode","Hybrid")=="Local only"
    private fun showOfflineSettings() {
        val options=arrayOf("Use on-device speech only","Enable public lock-screen controls")
        val checked=booleanArrayOf(settings.getBoolean("offlineSpeech",true),settings.getBoolean("lockControls",false))
        AlertDialog.Builder(this).setTitle("Offline & lock-screen")
            .setMultiChoiceItems(options,checked) { _, which, value -> checked[which]=value }
            .setPositiveButton("Save") { _,_ ->
                settings.edit().putBoolean("offlineSpeech",checked[0]).putBoolean("lockControls",checked[1]).apply()
                stopService(Intent(this,OrbService::class.java))
                reply("Saved. Enable floating orb again to refresh its notification. Lock-screen controls never expose private notes or chat.")
            }.setNegativeButton("Cancel",null).show()
    }
    private fun listen(){
        if(getSystemService(KeyguardManager::class.java).isDeviceLocked) return
        val offline=offlineSpeech()
        if(offline && (Build.VERSION.SDK_INT<31 || !SpeechRecognizer.isOnDeviceRecognitionAvailable(this))) {
            output.text="Offline speech is unavailable. Type a command or install an on-device speech model."; return
        }
        if(checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED){ requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO),1); return }
        if(!offline && !SpeechRecognizer.isRecognitionAvailable(this)){ reply("Speech recognition isn't available. You can type instead."); return }
        tts?.stop(); recognizer?.destroy(); recognizer=try { if(offline && Build.VERSION.SDK_INT>=31) SpeechRecognizer.createOnDeviceSpeechRecognizer(this) else SpeechRecognizer.createSpeechRecognizer(this) } catch(_:Exception) { output.text="Speech is unavailable; type instead."; return }
        recognizer?.setRecognitionListener(object:RecognitionListener {
            override fun onReadyForSpeech(p:Bundle?) { orb.state="listening"; output.text="Listening…" }
            override fun onBeginningOfSpeech(){}; override fun onRmsChanged(r:Float){}; override fun onBufferReceived(b:ByteArray?){}; override fun onEndOfSpeech(){orb.state="thinking"}; override fun onError(e:Int){orb.state="idle"; output.text="I couldn't hear that. Try again or type."}; override fun onResults(b:Bundle?){ val s=b?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull(); if(s!=null)command(s) else reply("Try again?") }; override fun onPartialResults(b:Bundle?){}; override fun onEvent(e:Int,b:Bundle?){}
        })
        try { recognizer?.startListening(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM).putExtra(RecognizerIntent.EXTRA_LANGUAGE,"en-IN").putExtra(RecognizerIntent.EXTRA_MAX_RESULTS,1)) } catch(_:Exception){reply("Voice input could not start.")}
    }
    override fun onRequestPermissionsResult(requestCode:Int,permissions:Array<out String>,grantResults:IntArray){super.onRequestPermissionsResult(requestCode,permissions,grantResults); if(requestCode==1 && grantResults.firstOrNull()==PackageManager.PERMISSION_GRANTED) listen(); if(requestCode==2 && grantResults.firstOrNull()==PackageManager.PERMISSION_GRANTED) startOrb() }
    private fun command(raw:String){
        if(getSystemService(KeyguardManager::class.java).isDeviceLocked) return
        if (busy) { output.text="I'm still working on your last question."; return }
        val input = raw.trim().replace(Regex("^(hey\\s+)?mals[,:]?\\s+", RegexOption.IGNORE_CASE), "")
        if (input.isBlank()) return
        orb.state="thinking"; val q=input.lowercase(Locale.ROOT).trim().trimEnd('?','!','.')
        val deviceAnswer=OfflineControls.execute(this,q)
        if(deviceAnswer!=null){ reply(deviceAnswer); return }
        when {
            q.startsWith("remember ") -> { val old=prefs.getString("notes","").orEmpty(); val note=input.substring(9).trim().take(1000); prefs.edit().putString("notes",(old+"\n"+note).trim().takeLast(12000)).apply(); reply("I'll keep that in my local notes.") }
            q=="what do you remember" || q=="my notes" -> reply(prefs.getString("notes","").orEmpty().ifBlank { "I haven't saved any notes yet." })
            q.startsWith("open ") -> openApp(q.removePrefix("open ").trim().trimEnd('.','?'))
            q in setOf("battery","battery percentage","what is my battery percentage","what\u0027s my battery percentage","what is my battery level","what\u0027s my battery level","check battery") -> { val b=getSystemService(BatteryManager::class.java).getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY); reply(if(b in 0..100) "Your battery is at $b percent." else "Battery level is unavailable.") }
            q in setOf("time","what time is it","what is the time","what\u0027s the time","current time") -> reply("It's ${DateFormat.getTimeInstance(DateFormat.SHORT).format(Date())}.")
            q in setOf("date","what is the date","what\u0027s the date","what day is it","today\u0027s date") -> reply("Today is ${DateFormat.getDateInstance(DateFormat.FULL).format(Date())}.")
            q in setOf("switch to 5g","switch to 4g","switch my network to 5g","switch my network to 4g","5g mode","4g mode") -> openApp("netswitch")
            q.startsWith("timer ") || q.startsWith("set timer ") -> { val minutes=Regex("\\d+").find(q)?.value?.toIntOrNull(); if(minutes==null || minutes !in 1..180) reply("Say timer followed by minutes, from one to 180.") else try{ startActivity(Intent(AlarmClock.ACTION_SET_TIMER).putExtra(AlarmClock.EXTRA_LENGTH,minutes*60).putExtra(AlarmClock.EXTRA_MESSAGE,"Mals timer")); reply("Opening the clock for a $minutes minute timer.") }catch(_:Exception){reply("No compatible clock app found.")} }
            q=="hi" || q=="hello" || q=="hey" -> reply("Hey! Mals here. What can I do for you?")
            else -> chat(input)
        }
    }
    private fun updateChatStatus() {
        val configured = engine.configured().map { it.label }
        chatStatus.text = if (configured.isEmpty()) "Local mode · No AI provider configured"
        else settings.getString("mode","Hybrid") + " · " + configured.joinToString(" / ")
    }
    private fun restoreHistory() {
        try {
            val data = JSONArray(settings.getString("history","[]"))
            for(i in 0 until data.length()) {
                val row = data.getJSONObject(i)
                val role = row.getString("role")
                if(role == "user" || role == "assistant") history.add(ChatTurn(role,row.getString("text").take(4000)))
            }
            while(history.size > 12) history.removeAt(0)
        } catch(_: Exception) { history.clear() }
    }
    private fun persistHistory() {
        if(!saveHistory) { settings.edit().remove("history").apply(); return }
        val data = JSONArray()
        history.forEach { data.put(JSONObject().put("role",it.role).put("text",it.text)) }
        settings.edit().putString("history", data.toString()).apply()
    }
    private fun clearChat() {
        generation++
        busy = false
        history.clear()
        persistHistory()
        updateChatStatus()
    }
    private fun showHistory() {
        val body = history.joinToString("\n\n") { (if(it.role=="user") "You" else "Mals") + ": " + it.text }
        AlertDialog.Builder(this).setTitle("Conversation history").setMessage(body.ifBlank { "No conversation yet." })
            .setPositiveButton("Close",null).setNeutralButton("Clear") { _,_ -> clearChat(); reply("Conversation cleared.") }.show()
    }
    private fun showAISettings() {
        if(busy) { output.text="Finish the current AI request before changing providers."; return }
        val panel = LinearLayout(this).apply { orientation=LinearLayout.VERTICAL; setPadding(dp(20),dp(8),dp(20),dp(8)) }
        fun label(s:String) { panel.addView(TextView(this).apply { text=s; setPadding(0,dp(8),0,0) }) }
        val modes = arrayOf("Hybrid","Groq","Gemini","OpenAI","Local only")
        label("Provider mode")
        val mode = Spinner(this)
        mode.adapter = ArrayAdapter(this,android.R.layout.simple_spinner_dropdown_item,modes)
        mode.setSelection(modes.indexOf(settings.getString("mode","Hybrid")).coerceAtLeast(0))
        panel.addView(mode)
        label("Hybrid uses configured providers in order; complex requests prefer Gemini. Fallback may send the same conversation to another enabled provider and incur API charges.")
        val fallback = CheckBox(this).apply { text="Allow cross-provider fallback"; isChecked=settings.getBoolean("fallback",false) }
        panel.addView(fallback)
        val keys=mutableMapOf<Provider,EditText>(); val models=mutableMapOf<Provider,EditText>()
        val removes=mutableMapOf<Provider,CheckBox>()
        for(p in Provider.values()) {
            label(p.label + " API key")
            val key=EditText(this).apply { setSingleLine(true); inputType=InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD; hint=if(engine.hasKey(p)) "Key saved · leave blank to keep" else "Paste your own API key"; importantForAutofill=android.view.View.IMPORTANT_FOR_AUTOFILL_NO }
            panel.addView(key); keys[p]=key
            val remove=CheckBox(this).apply { text="Remove "+p.label+" key" }; panel.addView(remove); removes[p]=remove
            val model=EditText(this).apply { setSingleLine(true); setText(engine.model(p)); hint="Model ID from provider console" }; panel.addView(model); models[p]=model
        }
        val keep=CheckBox(this).apply { text="Save conversation history on this device"; isChecked=saveHistory }; panel.addView(keep)
        val voice=CheckBox(this).apply { text="Speak replies"; isChecked=speakReplies }; panel.addView(voice)
        label("Keys are encrypted with Android Keystore. Chat prompts and recent turns are sent to the selected cloud provider. Local notes are never added automatically. Clearing local history does not delete provider-side records.")
        val scroll=ScrollView(this).apply { addView(panel) }
        val dialog=AlertDialog.Builder(this).setTitle("AI & privacy").setView(scroll).setNegativeButton("Cancel",null).setPositiveButton("Save",null).create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                try {
                    for(p in Provider.values()) {
                        val model=models.getValue(p).text.toString().trim()
                        val key=keys.getValue(p).text.toString().trim()
                        if((key.isNotBlank() || (engine.hasKey(p) && !removes.getValue(p).isChecked)) && !HybridEngine.validModel(model)) {
                            models.getValue(p).error="Enter a valid model ID"; return@setOnClickListener
                        }
                    }
                    for(p in Provider.values()) {
                        val key=keys.getValue(p).text.toString().trim()
                        val model=models.getValue(p).text.toString().trim()
                        engine.save(p,model,key,removes.getValue(p).isChecked)
                    }
                    saveHistory=keep.isChecked; speakReplies=voice.isChecked
                    settings.edit().putString("mode",mode.selectedItem.toString()).putBoolean("fallback",fallback.isChecked).putBoolean("saveHistory",saveHistory).putBoolean("speakReplies",speakReplies).apply()
                    persistHistory(); updateChatStatus(); dialog.dismiss()
                } catch(_:Exception) { Toast.makeText(this,"Could not save secure settings.",Toast.LENGTH_LONG).show() }
            }
        }
        dialog.show()
    }
    private fun chat(input:String) {
        val mode=settings.getString("mode","Hybrid") ?: "Hybrid"
        val candidates=engine.route(mode,input,settings.getBoolean("fallback",false))
        if(candidates.isEmpty()) { reply("Cloud chat is not configured. Open AI & privacy settings and add a provider key and model. Local commands still work."); return }
        busy=true
        val token=++generation
        val turns=history.toList()+ChatTurn("user",input.take(4000))
        orb.state="thinking"; output.text="Thinking…"; chatStatus.text="Connecting to "+candidates.first().label
        worker.execute {
            val result=engine.ask(candidates,turns)
            runOnUiThread {
                if(isFinishing || isDestroyed || token!=generation) return@runOnUiThread
                busy=false
                if(result.answer!=null) {
                    history.add(ChatTurn("user",input.take(4000)))
                    history.add(ChatTurn("assistant",result.answer.take(4000)))
                    while(history.size>12) history.removeAt(0)
                    persistHistory()
                    chatStatus.text=result.provider+" · "+result.model
                    reply(result.answer)
                } else {
                    updateChatStatus()
                    reply(result.error ?: "The AI request failed.")
                }
            }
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
    override fun onDestroy(){ generation++; worker.shutdownNow(); recognizer?.destroy(); tts?.stop(); tts?.shutdown(); super.onDestroy() }
}
