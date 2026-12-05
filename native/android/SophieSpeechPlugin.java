package com.sophie.hiluxsurf;

import android.app.Activity;
import android.content.Intent;
import android.speech.RecognizerIntent;
import androidx.activity.result.ActivityResult;
import com.getcapacitor.JSArray;
import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.ActivityCallback;
import com.getcapacitor.annotation.CapacitorPlugin;
import java.util.ArrayList;
import java.util.Locale;

@CapacitorPlugin(name = "SophieSpeech")
public class SophieSpeechPlugin extends Plugin {
    @PluginMethod
    public void startListening(PluginCall call) {
        try {
            Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-NZ");
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "en-NZ");
            intent.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1);
            intent.putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak to Sophie");
            if (intent.resolveActivity(getContext().getPackageManager()) == null) {
                call.reject("No Android speech-recognition service is installed on this phone.");
                return;
            }
            startActivityForResult(call, intent, "handleSpeechResult");
        } catch (Exception error) {
            call.reject("Could not start Android speech recognition: " + error.getMessage(), error);
        }
    }

    @ActivityCallback
    private void handleSpeechResult(PluginCall call, ActivityResult result) {
        if (call == null) return;
        if (result.getResultCode() != Activity.RESULT_OK || result.getData() == null) {
            call.reject("Speech recognition was cancelled or did not hear anything.");
            return;
        }
        ArrayList<String> matches = result.getData().getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
        if (matches == null || matches.isEmpty() || matches.get(0).trim().isEmpty()) {
            call.reject("Android speech recognition returned no words.");
            return;
        }
        JSObject response = new JSObject();
        response.put("transcript", matches.get(0).trim());
        call.resolve(response);
    }
}
