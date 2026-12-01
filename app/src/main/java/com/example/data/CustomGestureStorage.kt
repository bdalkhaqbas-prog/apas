package com.example.data

import android.content.Context
import android.util.Log
import com.example.model.ActionBinding
import com.example.model.BodyPartGroup
import com.example.model.CustomGesture
import com.example.model.CustomGestureModality
import com.example.model.EmaaAction
import com.example.model.FaceTriggerKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Local-only persistence for user-created whole-body, face, hand, and free-motion custom gestures.
 * Stores strictly normalized numeric feature sequences for only the active parts — NEVER images or media.
 */
class CustomGestureStorage(context: Context) {

    private val storageFile = File(context.applicationContext.filesDir, "emaa_custom_gestures.json")

    companion object {
        private const val TAG = "CustomGestureStorage"
    }

    suspend fun loadAll(): List<CustomGesture> = withContext(Dispatchers.IO) {
        if (!storageFile.exists()) return@withContext emptyList()
        try {
            val raw = storageFile.readText()
            if (raw.isBlank()) return@withContext emptyList()
            val array = JSONArray(raw)
            val list = mutableListOf<CustomGesture>()
            for (i in 0 until array.length()) {
                parseGesture(array.getJSONObject(i))?.let { list.add(it) }
            }
            list
        } catch (e: Exception) {
            Log.e(TAG, "Failed reading custom gestures", e)
            emptyList()
        }
    }

    suspend fun saveAll(gestures: List<CustomGesture>) = withContext(Dispatchers.IO) {
        try {
            val array = JSONArray()
            gestures.forEach { array.put(serializeGesture(it)) }
            val tempFile = File(storageFile.parentFile, "${storageFile.name}.tmp")
            tempFile.writeText(array.toString())
            if (!tempFile.renameTo(storageFile)) {
                storageFile.writeText(array.toString())
                tempFile.delete()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed saving custom gestures", e)
        }
    }

    private fun serializeGesture(g: CustomGesture): JSONObject {
        val obj = JSONObject()
        obj.put("id", g.id)
        obj.put("name", g.name)
        obj.put("modality", g.modality.name)
        if (g.faceTriggerKind != null) {
            obj.put("faceTriggerKind", g.faceTriggerKind.name)
        }
        obj.put("enabled", g.enabled)
        obj.put("isStaticPose", g.isStaticPose)
        obj.put("treatBothHandsSame", g.treatBothHandsSame)
        obj.put("consistencyScore", g.consistencyScore)
        obj.put("sensitivity", g.sensitivity.toDouble())
        obj.put("createdAtMs", g.createdAtMs)

        val bindingObj = JSONObject().apply {
            put("action", g.binding.action.name)
            put("targetPackageName", g.binding.targetPackageName ?: JSONObject.NULL)
            put("targetAppName", g.binding.targetAppName ?: JSONObject.NULL)
            put("startX", g.binding.startX.toDouble())
            put("startY", g.binding.startY.toDouble())
            put("endX", g.binding.endX.toDouble())
            put("endY", g.binding.endY.toDouble())
        }
        obj.put("binding", bindingObj)

        // Legacy flat templates
        obj.put("templates", serializeTemplateList(g.templates))

        // Active body part names
        val partsArr = JSONArray()
        for (part in g.activeParts) {
            partsArr.put(part.name)
        }
        obj.put("activeParts", partsArr)

        // Per-part normalized numeric feature sequences (ONLY active parts)
        val partTemplatesObj = JSONObject()
        for ((part, tplList) in g.partTemplates) {
            partTemplatesObj.put(part.name, serializeTemplateList(tplList))
        }
        obj.put("partTemplates", partTemplatesObj)

        return obj
    }

    private fun serializeTemplateList(list: List<List<FloatArray>>): JSONArray {
        val templatesArr = JSONArray()
        for (sequence in list) {
            val seqArr = JSONArray()
            for (frame in sequence) {
                val frameArr = JSONArray()
                for (v in frame) {
                    // Round to 4 decimals for compact numeric-only storage
                    frameArr.put(kotlin.math.round(v * 10000.0) / 10000.0)
                }
                seqArr.put(frameArr)
            }
            templatesArr.put(seqArr)
        }
        return templatesArr
    }

    private fun parseTemplateList(templatesArr: JSONArray?): List<List<FloatArray>> {
        if (templatesArr == null) return emptyList()
        val templates = mutableListOf<List<FloatArray>>()
        for (t in 0 until templatesArr.length()) {
            val seqArr = templatesArr.getJSONArray(t)
            val seq = mutableListOf<FloatArray>()
            for (f in 0 until seqArr.length()) {
                val frameArr = seqArr.getJSONArray(f)
                val floats = FloatArray(frameArr.length()) { idx ->
                    frameArr.getDouble(idx).toFloat()
                }
                seq.add(floats)
            }
            if (seq.isNotEmpty()) templates.add(seq)
        }
        return templates
    }

    private fun parseGesture(obj: JSONObject): CustomGesture? {
        return try {
            val id = obj.getString("id")
            val name = obj.getString("name")
            val modality = CustomGestureModality.entries.firstOrNull {
                it.name == obj.optString("modality")
            } ?: CustomGestureModality.BODY

            val triggerStr = obj.optString("faceTriggerKind", "")
            val faceTriggerKind = if (triggerStr.isNotBlank()) {
                FaceTriggerKind.entries.firstOrNull { it.name == triggerStr }
            } else {
                null
            }

            val bObj = obj.optJSONObject("binding")
            val action = EmaaAction.entries.firstOrNull {
                it.name == bObj?.optString("action")
            } ?: EmaaAction.NEXT_VIDEO

            val binding = ActionBinding(
                action = action,
                targetPackageName = bObj?.optString("targetPackageName")?.takeIf { it.isNotBlank() && it != "null" },
                targetAppName = bObj?.optString("targetAppName")?.takeIf { it.isNotBlank() && it != "null" },
                startX = (bObj?.optDouble("startX", 0.5) ?: 0.5).toFloat(),
                startY = (bObj?.optDouble("startY", 0.5) ?: 0.5).toFloat(),
                endX = (bObj?.optDouble("endX", 0.5) ?: 0.5).toFloat(),
                endY = (bObj?.optDouble("endY", 0.25) ?: 0.25).toFloat()
            )

            val templates = parseTemplateList(obj.optJSONArray("templates"))

            val activeParts = LinkedHashSet<BodyPartGroup>()
            val partsArr = obj.optJSONArray("activeParts")
            if (partsArr != null) {
                for (i in 0 until partsArr.length()) {
                    val pName = partsArr.optString(i)
                    BodyPartGroup.entries.firstOrNull { it.name == pName }?.let { activeParts.add(it) }
                }
            }

            val partTemplates = LinkedHashMap<BodyPartGroup, List<List<FloatArray>>>()
            val ptObj = obj.optJSONObject("partTemplates")
            if (ptObj != null) {
                val keys = ptObj.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    val part = BodyPartGroup.entries.firstOrNull { it.name == key } ?: continue
                    val parsed = parseTemplateList(ptObj.optJSONArray(key))
                    if (parsed.isNotEmpty()) partTemplates[part] = parsed
                }
            }

            CustomGesture(
                id = id,
                name = name,
                modality = modality,
                faceTriggerKind = faceTriggerKind,
                enabled = obj.optBoolean("enabled", true),
                binding = binding,
                templates = templates,
                activeParts = activeParts,
                partTemplates = partTemplates,
                isStaticPose = obj.optBoolean("isStaticPose", false),
                treatBothHandsSame = obj.optBoolean("treatBothHandsSame", false),
                consistencyScore = obj.optInt("consistencyScore", 100),
                sensitivity = obj.optDouble("sensitivity", 0.6).toFloat(),
                createdAtMs = obj.optLong("createdAtMs", System.currentTimeMillis())
            )
        } catch (e: Exception) {
            Log.w(TAG, "Skipping malformed gesture entry: ${e.message}")
            null
        }
    }
}
