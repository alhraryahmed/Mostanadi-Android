            android.util.Log.e("MostanadiVoice", "Microphone permission denied", error)
        } catch (error: android.content.ActivityNotFoundException) {
            voiceListening = false
            voiceStatus = "لا توجد خدمة للتعرف على الكلام. فعّل خدمة Google للكتابة بالصوت أو استخدم البحث الكتابي."
        } catch (error: Exception) {
            voiceListening = false
            android.util.Log.e("MostanadiVoice", "Unable to launch system speech recognizer", error)
            voiceStatus = "تعذر فتح التسجيل الصوتي. يمكنك استخدام البحث الكتابي."
        }
    }
    activity.setMicrophonePermissionHandler { granted ->
        if (granted) {
            showMicPermissionDialog = false
            startVoiceRecognition()
        } else {
            voiceListening = false