package com.mals.assistant

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.os.BatteryManager
import java.text.DateFormat
import java.util.Date
import java.util.Locale

object OfflineControls {
    fun execute(context:Context,raw:String,locked:Boolean=false):String? {
        val q=raw.trim().lowercase(Locale.ROOT).replace(Regex("^(hey\\s+)?mals[,:]?\\s+"),"").trimEnd('?','!','.')
        return when(q) {
            "battery","battery level","battery percentage","check battery","what's my battery percentage","what is my battery percentage","what's my battery level","what is my battery level" -> {
                val b=context.getSystemService(BatteryManager::class.java).getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
                if(b in 0..100) "Battery: $b percent." else "Battery level unavailable."
            }
            "charging","am i charging","is my phone charging" -> if(context.getSystemService(BatteryManager::class.java).isCharging) "Your phone is charging." else "Your phone is not charging."
            "time","what time is it","what is the time","what's the time","current time" -> "It's "+DateFormat.getTimeInstance(DateFormat.SHORT).format(Date())+"."
            "date","today's date","what is the date","what's the date","what day is it" -> DateFormat.getDateInstance(DateFormat.FULL).format(Date())
            "flashlight on","torch on","turn on flashlight","turn on the flashlight","turn on torch" -> torch(context,true)
            "flashlight off","torch off","turn off flashlight","turn off the flashlight","turn off torch" -> torch(context,false)
            "volume up","increase volume","volume down","decrease volume" -> if(locked) "Unlock your phone for volume controls." else {
                try {
                    val a=context.getSystemService(AudioManager::class.java)
                    a.adjustStreamVolume(AudioManager.STREAM_MUSIC,if(q=="volume up"||q=="increase volume")AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER,AudioManager.FLAG_SHOW_UI)
                    "Media volume adjusted."
                }catch(_:Exception){"Media volume unavailable."}
            }
            else -> null
        }
    }
    private fun torch(context:Context,on:Boolean):String {
        if(context.checkSelfPermission(Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED)
            return "Unlock your phone and grant flashlight permission in Mals."
        return try {
            val manager=context.getSystemService(CameraManager::class.java)
            val id=manager.cameraIdList.firstOrNull {
                manager.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE)==true
            } ?: return "No flashlight found."
            manager.setTorchMode(id,on)
            if(on)"Flashlight on." else "Flashlight off."
        } catch(_:Exception) {"Flashlight unavailable. Another app or Android may be using the camera."}
    }
}
