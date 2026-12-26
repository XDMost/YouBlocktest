package com.most.youblock

import android.util.Log
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/** Чтение и запись визуальных скриптов объекта в assets/objects/<obj>/scripts.json. */
object ScriptStorage {
    private const val TAG = "ScriptStorage"
    private const val FILE_NAME = "scripts.json"
    private const val VERSION = 1

    fun load(objectDir: File): List<ScriptBlock> {
        val file = File(objectDir, FILE_NAME)
        if (!file.exists()) return emptyList()
        return try {
            val root = JSONObject(file.readText())
            val array = root.optJSONArray("blocks") ?: return emptyList()
            buildList(array.length()) {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val typeId = obj.optString("typeId", "")
                    if (typeId.isEmpty() || BrickCatalog.byId(typeId) == null) continue
                    val id = obj.optString("id", "").ifBlank { UUID.randomUUID().toString() }
                    val paramsObj = obj.optJSONObject("params")
                    val params = buildMap {
                        if (paramsObj != null) {
                            val keys = paramsObj.keys()
                            while (keys.hasNext()) {
                                val key = keys.next()
                                put(key, paramsObj.optString(key, ""))
                            }
                        }
                    }
                    val frozen = obj.optBoolean("frozen", false)
                    add(ScriptBlock(id = id, typeId = typeId, params = params, frozen = frozen))
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error loading scripts from ${file.absolutePath}", e)
            emptyList()
        }
    }

    fun save(objectDir: File, blocks: List<ScriptBlock>): Boolean {
        return try {
            if (!objectDir.exists()) objectDir.mkdirs()
            val array = JSONArray()
            for (block in blocks) {
                val paramsObj = JSONObject()
                for ((k, v) in block.params) {
                    paramsObj.put(k, v)
                }
                array.put(
                    JSONObject().apply {
                        put("id", block.id)
                        put("typeId", block.typeId)
                        put("params", paramsObj)
                        put("frozen", block.frozen)
                    }
                )
            }
            val root = JSONObject().apply {
                put("version", VERSION)
                put("blocks", array)
            }
            File(objectDir, FILE_NAME).writeText(root.toString(2))
            true
        } catch (e: Exception) {
            Log.e(TAG, "Error saving scripts to ${objectDir.absolutePath}", e)
            false
        }
    }
}
