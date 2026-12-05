package com.mals.assistant

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.speech.*
import android.speech.tts.TextToSpeech
import android.view.Gravity
import android.view.WindowManager
import android.view.WindowInsets
import android.widget.*
import java.util.Locale

/** Deliberately isolated from credentials, personal notes, chat and app launching. */
class LockActivity:Activity() {
    private lateinit var output:TextView
    private lateinit var orb:OrbView
    private var speech:SpeechRecognizer?=null
    private var tts:TextToSpeech?=null
    private var offlineVoice=false
    override fun onCreate(savedInstanceState:Bundle?) {
        super.onCreate(savedInstanceState)
        if(!getSharedPreferences("ai_settings",MODE_PRIVATE).getBoolean("lockControls",false)){finish();return}
        if(Build.VERSION.SDK_INT>=27)setShowWhenLocked(true)
        else window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED)
        val root=LinearLayout(this).apply {
            orientation=LinearLayout.VERTICAL; gravity=Gravity.CENTER_HORIZONTAL
            setPadding(dp(24),dp(30),dp(24),dp(24)); setBackgroundColor(Color.rgb(7,15,30))
        }
        fun label(s:String,size:Float)=TextView(this).apply {text=s;textSize=size;setTextColor(Color.WHITE);gravity=Gravity.CENTER}
        fun button(s:String,action:()->Unit){root.addView(Button(this).apply{text=s;setOnClickListener{action()}},LinearLayout.LayoutParams(-1,-2))}
        root.addView(label("MALS · LOCK MODE",24f))
        orb=OrbView(this);root.addView(orb,LinearLayout.LayoutParams(dp(150),dp(150)))
        output=label("Offline controls. Private features require unlocking.",17f);root.addView(output)
        button("Tap to talk offline"){listen()}
        button("Battery"){command("battery")}
        button("Time and date"){reply((OfflineControls.execute(this,"time",true).orEmpty())+" "+OfflineControls.execute(this,"date",true).orEmpty())}
        button("Flashlight on"){command("flashlight on")}
        button("Flashlight off"){command("flashlight off")}
        button("Close"){finish()}
        root.addView(label("No cloud requests, personal data or unlock bypass.",12f))
        val scroll=ScrollView(this).apply{addView(root)}
        scroll.setOnApplyWindowInsetsListener { v, ins -> if(Build.VERSION.SDK_INT>=30){val i=ins.getInsets(WindowInsets.Type.systemBars());v.setPadding(i.left,i.top,i.right,i.bottom)};ins }
        setContentView(scroll)
        tts=TextToSpeech(this){status->
            if(status==TextToSpeech.SUCCESS){
                val voices=tts?.voices.orEmpty().filter{!it.isNetworkConnectionRequired && it.locale.language=="en"}
                val voice=voices.firstOrNull{it.name.contains("female",true)}?:voices.firstOrNull()
                offlineVoice=voice!=null && tts?.setVoice(voice)==TextToSpeech.SUCCESS
                tts?.setPitch(1.12f)
            }
        }
    }
    private fun dp(v:Int)=(v*resources.displayMetrics.density).toInt()
    private fun reply(s:String){output.text=s;orb.state="idle";if(offlineVoice)tts?.speak(s,TextToSpeech.QUEUE_FLUSH,null,"lock")}
    private fun command(q:String){
        if(!getSharedPreferences("ai_settings",MODE_PRIVATE).getBoolean("lockControls",false)){finish();return}
        reply(OfflineControls.execute(this,q,true) ?: "Unlock your phone for other commands. Here I can check time, date, battery and flashlight.")
    }
    private fun listen(){
        if(checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED){reply("Unlock and grant microphone permission in Mals first.");return}
        if(Build.VERSION.SDK_INT<31 || !SpeechRecognizer.isOnDeviceRecognitionAvailable(this)){reply("Offline speech model unavailable. Use the buttons.");return}
        tts?.stop();speech?.destroy()
        try {
            speech=SpeechRecognizer.createOnDeviceSpeechRecognizer(this)
            speech?.setRecognitionListener(object:RecognitionListener{
                override fun onReadyForSpeech(p:Bundle?){orb.state="listening";output.text="Listening offline…"}
                override fun onBeginningOfSpeech(){}
                override fun onRmsChanged(v:Float){}
                override fun onBufferReceived(b:ByteArray?){}
                override fun onEndOfSpeech(){orb.state="thinking"}
                override fun onError(e:Int){reply("Offline speech failed. Use the buttons or download a speech model.")}
                override fun onResults(b:Bundle?){val q=b?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull();if(q!=null)command(q)else reply("Try again.")}
                override fun onPartialResults(b:Bundle?){}
                override fun onEvent(e:Int,b:Bundle?){}
            })
            speech?.startListening(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM).putExtra(RecognizerIntent.EXTRA_LANGUAGE,"en-IN"))
        }catch(_:Exception){reply("Offline speech is unavailable. Use the buttons.")}
    }
    override fun onPause(){speech?.cancel();tts?.stop();super.onPause()}
    override fun onDestroy(){speech?.destroy();tts?.shutdown();super.onDestroy()}
}
