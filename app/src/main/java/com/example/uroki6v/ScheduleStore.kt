package com.example.uroki6v

import android.app.Application
import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.time.DayOfWeek
import java.time.LocalTime

/** Хранит расписание в настройках приложения (одной JSON-строкой). */
object ScheduleStore {
    private const val KEY = "schedule_json"

    /**
     * true  — на самом первом запуске уже стоит расписание 6В с подобранными цветами;
     * false — приложение стартует пустым ("Пока ничего не настроено").
     */
    private const val PRELOAD_SAMPLE = true

    private fun sp(ctx: Context) =
        ctx.applicationContext.getSharedPreferences("uroki", Context.MODE_PRIVATE)

    /** Читает расписание с телефона. Если ничего нет (первый запуск) — расписание пустое. */
    fun load(ctx: Context) {
        val s = sp(ctx).getString(KEY, null)
        val first = if (PRELOAD_SAMPLE) SampleSchedule.build() else ScheduleData()
        Schedule.set(if (s == null) first else (parse(s) ?: ScheduleData()))
    }

    /** Сохраняет и сразу делает текущим для таймеров и виджетов. */
    fun save(ctx: Context, data: ScheduleData) {
        sp(ctx).edit().putString(KEY, toJson(data)).apply()
        Schedule.set(data)
    }

    private fun toJson(d: ScheduleData): String {
        val root = JSONObject()
        root.put("v", 1)
        root.put("label", d.label)
        val days = JSONObject()
        for ((dow, list) in d.days) {
            if (list.isEmpty()) continue
            val arr = JSONArray()
            for (l in list) {
                val o = JSONObject()
                o.put("name", l.name)
                o.put("room", l.room)
                o.put("short", l.short)
                o.put("note", l.note)
                o.put("start", l.start.toString())
                o.put("end", l.end.toString())
                arr.put(o)
            }
            days.put(dow.name, arr)
        }
        root.put("days", days)
        val sc = JSONObject()
        for ((k, v) in d.subjectColors) sc.put(k, v)
        root.put("subjectColors", sc)
        val dc = JSONObject()
        for ((k, v) in d.dayColors) dc.put(k, v)
        root.put("dayColors", dc)
        return root.toString()
    }

    private fun parse(s: String): ScheduleData? {
        return try {
            val root = JSONObject(s)
            val days = LinkedHashMap<DayOfWeek, List<LessonDef>>()
            val dj = root.optJSONObject("days")
            if (dj != null) {
                for (dow in DayOfWeek.values()) {
                    val arr = dj.optJSONArray(dow.name) ?: continue
                    val list = ArrayList<LessonDef>()
                    for (i in 0 until arr.length()) {
                        val o = arr.getJSONObject(i)
                        list.add(
                            LessonDef(
                                name = o.optString("name"),
                                room = o.optString("room"),
                                short = o.optString("short"),
                                note = o.optString("note"),
                                start = LocalTime.parse(o.getString("start")),
                                end = LocalTime.parse(o.getString("end")),
                            ),
                        )
                    }
                    days[dow] = list
                }
            }
            ScheduleData(
                label = root.optString("label"),
                days = days,
                subjectColors = readColors(root.optJSONObject("subjectColors")),
                dayColors = readColors(root.optJSONObject("dayColors")),
            )
        } catch (e: Exception) {
            null
        }
    }

    private fun readColors(o: JSONObject?): Map<String, Int> {
        val out = LinkedHashMap<String, Int>()
        if (o == null) return out
        val keys = o.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            out[k] = o.getInt(k)
        }
        return out
    }
}

/** Запускается раньше виджетов и сервиса: загружает расписание, чтобы они его сразу видели. */
class App : Application() {
    override fun onCreate() {
        super.onCreate()
        ScheduleStore.load(this)
    }
}
