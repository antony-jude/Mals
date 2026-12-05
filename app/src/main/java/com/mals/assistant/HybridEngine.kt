package com.mals.assistant

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.net.URL
import java.net.HttpURLConnection
import java.security.KeyStore
import java.util.Locale
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

enum class Provider(val label:String,val defaultModel:String) {
    GROQ("Groq","openai/gpt-oss-20b"),
    GEMINI("Gemini",""),
    OPENAI("OpenAI","")
}
data class ChatTurn(val role:String,val text:String)
data class AIResult(val answer:String?=null,val provider:String="",val model:String="",val error:String?=null)

class HybridEngine(context:Context) {
    private val prefs=context.getSharedPreferences("ai_providers",Context.MODE_PRIVATE)
    private val alias="mals-provider-v2"
    companion object {
        private const val SYSTEM="You are Mals, a friendly, concise personal digital companion. Answer naturally in the user's language. Be honest about uncertainty. Never claim you performed a device action. You cannot access device data or execute commands; only the local app can. Do not ask for secrets."
        fun validModel(s:String)=s.length in 1..120 && s.matches(Regex("[A-Za-z0-9][A-Za-z0-9._:/-]*")) && !s.contains("..")
    }
    private fun secret():SecretKey {
        val store=KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val old=store.getKey(alias,null) as? SecretKey
        if(old!=null)return old
        val generator=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore")
        generator.init(KeyGenParameterSpec.Builder(alias,KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256).build())
        return generator.generateKey()
    }
    fun hasKey(p:Provider)=prefs.contains(p.name+"_key")
    fun model(p:Provider)=prefs.getString(p.name+"_model",p.defaultModel) ?: p.defaultModel
    fun save(p:Provider,model:String,key:String,remove:Boolean) {
        val edit=prefs.edit().putString(p.name+"_model",model)
        if(remove) edit.remove(p.name+"_key")
        else if(key.isNotBlank()) {
            val c=Cipher.getInstance("AES/GCM/NoPadding")
            c.init(Cipher.ENCRYPT_MODE,secret())
            val data=c.doFinal(key.toByteArray(Charsets.UTF_8))
            edit.putString(p.name+"_key",Base64.encodeToString(c.iv,Base64.NO_WRAP)+":"+Base64.encodeToString(data,Base64.NO_WRAP))
        }
        check(edit.commit())
    }
    private fun key(p:Provider):String? {
        val value=prefs.getString(p.name+"_key",null) ?: return null
        val parts=value.split(":",limit=2)
        val c=Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE,secret(),GCMParameterSpec(128,Base64.decode(parts[0],Base64.NO_WRAP)))
        return String(c.doFinal(Base64.decode(parts[1],Base64.NO_WRAP)),Charsets.UTF_8)
    }
    fun configured()=Provider.values().filter { hasKey(it) && validModel(model(it)) }
    fun route(mode:String,input:String,fallback:Boolean):List<Provider> {
        val available=configured()
        if(mode=="Local only")return emptyList()
        if(mode!="Hybrid")return available.filter { it.label==mode }
        val q=input.lowercase(Locale.ROOT)
        val complex=q.length>200 || listOf("analyze","analyse","compare","research","debug","architecture","explain in detail").any { q.contains(it) }
        val order=if(complex) listOf(Provider.GEMINI,Provider.GROQ,Provider.OPENAI) else listOf(Provider.GROQ,Provider.GEMINI,Provider.OPENAI)
        val eligible=order.filter { it in available }
        return if(fallback)eligible else eligible.take(1)
    }
    fun ask(candidates:List<Provider>,turns:List<ChatTurn>):AIResult {
        val failures=mutableListOf<String>()
        for(p in candidates) {
            if(Thread.currentThread().isInterrupted)break
            val m=model(p)
            try {
                val token=key(p) ?: throw IllegalStateException("Missing key")
                val answer=request(p,m,token,turns.takeLast(13))
                if(answer.isBlank())return AIResult(error=p.label+" returned no text. Try a different prompt or model.")
                return AIResult(answer=answer.take(12000),provider=p.label,model=m)
            } catch(e:ProviderFailure) {
                failures.add(p.label+": HTTP "+e.status)
                if(e.status !in listOf(401,403,404,429,500,502,503,504))break
            } catch(_:java.io.IOException) {
                failures.add(p.label+": network error")
            } catch(_:Exception) {
                failures.add(p.label+": configuration or response error")
                break
            }
        }
        return AIResult(error="AI unavailable. "+failures.joinToString("; ")+". Check your model, key, internet or quota.")
    }
    private class ProviderFailure(val status:Int):Exception()
    private fun request(p:Provider,m:String,token:String,turns:List<ChatTurn>):String {
        require(validModel(m))
        val gem=p==Provider.GEMINI
        if(gem)require(m.matches(Regex("[A-Za-z0-9][A-Za-z0-9._-]*")))
        val url=when(p) {
            Provider.GROQ -> "https://api.groq.com/openai/v1/chat/completions"
            Provider.OPENAI -> "https://api.openai.com/v1/chat/completions"
            Provider.GEMINI -> "https://generativelanguage.googleapis.com/v1beta/models/"+m+":generateContent"
        }
        val messages=JSONArray()
        val payload=if(gem) {
            turns.forEach { messages.put(JSONObject().put("role",if(it.role=="assistant")"model" else "user").put("parts",JSONArray().put(JSONObject().put("text",it.text)))) }
            JSONObject().put("systemInstruction",JSONObject().put("parts",JSONArray().put(JSONObject().put("text",SYSTEM))))
                .put("contents",messages).put("generationConfig",JSONObject().put("maxOutputTokens",2048))
        } else {
            messages.put(JSONObject().put("role","system").put("content",SYSTEM))
            turns.forEach { messages.put(JSONObject().put("role",it.role).put("content",it.text)) }
            JSONObject().put("model",m).put("messages",messages).put("max_completion_tokens",2048)
        }
        val connection=URL(url).openConnection() as HttpURLConnection
        try {
            connection.instanceFollowRedirects=false
            connection.requestMethod="POST"; connection.connectTimeout=12000; connection.readTimeout=45000
            connection.doOutput=true
            connection.setRequestProperty("Content-Type","application/json; charset=utf-8")
            if(gem)connection.setRequestProperty("x-goog-api-key",token) else connection.setRequestProperty("Authorization","Bearer "+token)
            connection.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
            val status=connection.responseCode
            if(status !in 200..299)throw ProviderFailure(status)
            val buffer=CharArray(4096)
            val body=StringBuilder()
            connection.inputStream.bufferedReader(Charsets.UTF_8).use { reader ->
                while(true) { val n=reader.read(buffer); if(n<0)break; if(body.length+n>1000000)throw java.io.IOException("Response too large"); body.append(buffer,0,n) }
            }
            val response=JSONObject(body.toString())
            if(gem) {
                val parts=response.optJSONArray("candidates")?.optJSONObject(0)?.optJSONObject("content")?.optJSONArray("parts") ?: return ""
                return (0 until parts.length()).mapNotNull { i -> parts.optJSONObject(i)?.takeUnless { it.optBoolean("thought",false) }?.optString("text") }.joinToString("\n").trim()
            }
            return response.optJSONArray("choices")?.optJSONObject(0)?.optJSONObject("message")?.optString("content","")?.trim().orEmpty()
        } finally { connection.disconnect() }
    }
}
