package com.most.youblock

import java.util.UUID

/** Категории блоков в стиле Pocket Code (Catrobat). */
enum class BrickCategory(
    val id: String,
    val titleRu: String,
    val titleEn: String,
    val descRu: String,
    val descEn: String,
    val colorHex: Long,
    val borderHex: Long
) {
    EVENT(
        id = "event",
        titleRu = "События",
        titleEn = "Event",
        descRu = "Запуск скриптов и сообщения",
        descEn = "Triggers and broadcasts",
        colorHex = 0xFFE67E22,
        borderHex = 0xFFBF6516
    ),
    CONTROL(
        id = "control",
        titleRu = "Управление",
        titleEn = "Control",
        descRu = "Циклы, условия, ожидание и сцены",
        descEn = "Loops, conditions, waits, scenes",
        colorHex = 0xFFD9951A,
        borderHex = 0xFFB07812
    ),
    MOTION(
        id = "motion",
        titleRu = "Движение",
        titleEn = "Motion",
        descRu = "Позиция, шаги, поворот и скольжение",
        descEn = "Position, steps, rotation, glide",
        colorHex = 0xFF3E84E5,
        borderHex = 0xFF2B64B8
    ),
    LOOKS(
        id = "looks",
        titleRu = "Образы",
        titleEn = "Looks",
        descRu = "Внешность, размер, показ и речь",
        descEn = "Appearance, size, visibility, say",
        colorHex = 0xFF43A047,
        borderHex = 0xFF2E7D32
    ),
    SOUND(
        id = "sound",
        titleRu = "Звуки",
        titleEn = "Sound",
        descRu = "Воспроизведение и громкость",
        descEn = "Playback and volume",
        colorHex = 0xFF8E44AD,
        borderHex = 0xFF6C3483
    ),
    DATA(
        id = "data",
        titleRu = "Данные",
        titleEn = "Data",
        descRu = "Переменные и текст",
        descEn = "Variables and text",
        colorHex = 0xFFD94F57,
        borderHex = 0xFFB03A41
    ),
    THREE_D(
        id = "three_d",
        titleRu = "3D и Камера",
        titleEn = "3D & Camera",
        descRu = "Движение, поворот, размер и камера",
        descEn = "Move, rotate, size and control camera",
        colorHex = 0xFF2B7A9B,
        borderHex = 0xFF1E5770
    ),
    TEXT_FIELDS(
        id = "text_fields",
        titleRu = "Текстовые поля",
        titleEn = "Text Fields",
        descRu = "Создание и чтение полей ввода",
        descEn = "Create and read text input fields",
        colorHex = 0xFF1F9D8B,
        borderHex = 0xFF147063
    ),
    JOYSTICK(
        id = "joystick",
        titleRu = "Джойстик",
        titleEn = "Joystick",
        descRu = "Экранный джойстик и управление",
        descEn = "On-screen touch joystick controls",
        colorHex = 0xFF6D5DF6,
        borderHex = 0xFF4F41CC
    ),
    VIDEO(
        id = "video",
        titleRu = "Видео",
        titleEn = "Video",
        descRu = "Воспроизведение и позиция видео",
        descEn = "Video playback and placement",
        colorHex = 0xFFB03A7E,
        borderHex = 0xFF82275C
    ),
    PHYSICS(
        id = "physics",
        titleRu = "Физика",
        titleEn = "Physics",
        descRu = "Гравитация, скорость, импульс и отскок",
        descEn = "Gravity, velocity, impulse, bounce",
        colorHex = 0xFF5C6BC0,
        borderHex = 0xFF3F4EA3
    ),
    LIGHT(
        id = "light",
        titleRu = "Свет",
        titleEn = "Light",
        descRu = "Точечный, направленный и общий свет",
        descEn = "Point, directional and ambient lights",
        colorHex = 0xFFD4A017,
        borderHex = 0xFFA67C10
    );

    fun title(isEn: Boolean): String = if (isEn) titleEn else titleRu
    fun desc(isEn: Boolean): String = if (isEn) descEn else descRu
}

/** Подкатегории внутри разделов «3D и Камера» и «Данные». */
enum class BrickSubcategory(
    val id: String,
    val titleRu: String,
    val titleEn: String,
    val colorHex: Long,
    val category: BrickCategory = BrickCategory.THREE_D
) {
    TRANSFORM("transform", "Движение и поворот", "Move & Rotate", 0xFF3E84E5, BrickCategory.THREE_D),
    CAMERA("camera", "Камера", "Camera", 0xFF1F9D8B, BrickCategory.THREE_D),
    SIZE_COLOR("size_color", "Размер и цвет", "Size & Color", 0xFF43A047, BrickCategory.THREE_D),
    VARIABLES("variables", "Переменные", "Variables", 0xFFD94F57, BrickCategory.DATA),
    TEXT("text", "Текст", "Text", 0xFF1F9D8B, BrickCategory.DATA);

    fun title(isEn: Boolean): String = if (isEn) titleEn else titleRu
}

/** Режим сцены, для которого предназначен блок. */
enum class BrickSceneMode { BOTH, ONLY_2D, ONLY_3D }

/** Визуальная форма блока. */
enum class BrickShape {
    /** Шапка события (Event hat) — скруглённый верх, выступ снизу. */
    HAT,
    /** Обычный стыкуемый блок — паз сверху, выступ снизу. */
    STACK,
    /** Начало цикла / условия (Повторить, Всегда, Если). */
    CAP_START,
    /** Средняя ветка условия (Иначе). */
    MID_BRANCH,
    /** Завершение цикла / условия (Конец). */
    CAP_END
}

enum class BrickParamType {
    NUMBER,
    TEXT,
    CHOICE,
    SOUND,
    VARIABLE,
    FONT,
    LOOK,
    SCENE,
    MODEL,
    VIDEO,
    OBJECT
}

data class BrickParamDef(
    val key: String,
    val labelRu: String,
    val labelEn: String,
    val type: BrickParamType,
    val defaultValue: String,
    val choicesRu: List<String> = emptyList(),
    val choicesEn: List<String> = emptyList()
) {
    fun label(isEn: Boolean): String = if (isEn) labelEn else labelRu
    fun choices(isEn: Boolean): List<String> = if (isEn) choicesEn else choicesRu
}

/** Фрагмент текста или встроенной ячейки параметра внутри строки блока. */
sealed class BrickSegment {
    data class Label(val text: String) : BrickSegment()
    data class Param(val key: String) : BrickSegment()
}

data class BrickTypeDef(
    val typeId: String,
    val category: BrickCategory,
    val shape: BrickShape,
    val templateRu: String,
    val templateEn: String,
    val params: List<BrickParamDef> = emptyList(),
    val autoCloseTypeId: String? = null,
    val subcategory: BrickSubcategory? = null,
    val sceneMode: BrickSceneMode = BrickSceneMode.BOTH
) {
    fun template(isEn: Boolean): String = if (isEn) templateEn else templateRu

    fun segments(isEn: Boolean): List<BrickSegment> {
        val raw = template(isEn)
        val result = mutableListOf<BrickSegment>()
        var cursor = 0
        while (cursor < raw.length) {
            val open = raw.indexOf('{', cursor)
            if (open == -1) {
                val tail = raw.substring(cursor)
                if (tail.isNotEmpty()) result.add(BrickSegment.Label(tail))
                break
            }
            if (open > cursor) {
                result.add(BrickSegment.Label(raw.substring(cursor, open)))
            }
            val close = raw.indexOf('}', open + 1)
            if (close == -1) {
                result.add(BrickSegment.Label(raw.substring(open)))
                break
            }
            val key = raw.substring(open + 1, close)
            result.add(BrickSegment.Param(key))
            cursor = close + 1
        }
        return result
    }

    fun defaultParams(): Map<String, String> =
        params.associate { it.key to it.defaultValue }

    fun paramDef(key: String): BrickParamDef? =
        params.firstOrNull { it.key == key }
}

/** Экземпляр блока в скрипте объекта. */
data class ScriptBlock(
    val id: String = UUID.randomUUID().toString(),
    val typeId: String,
    val params: Map<String, String> = emptyMap(),
    val frozen: Boolean = false
) {
    val def: BrickTypeDef?
        get() = BrickCatalog.byId(typeId)

    fun valueOf(key: String): String =
        params[key] ?: def?.paramDef(key)?.defaultValue ?: ""
}

/** Предвычисленные данные визуального отображения блока (отступ, отступ перед шапкой и т.д.). */
data class LayoutScriptBlock(
    val block: ScriptBlock,
    val index: Int,
    val def: BrickTypeDef,
    val indentLevel: Int,
    val isStackStart: Boolean,
    val isStackEnd: Boolean
)

/** Каталог всех блоков в стиле Pocket Code. */
object BrickCatalog {
    val all: List<BrickTypeDef> = listOf(
        // ---------- События (Event) ----------
        BrickTypeDef(
            typeId = "when_started",
            category = BrickCategory.EVENT,
            shape = BrickShape.HAT,
            templateRu = "Когда сцена стартует",
            templateEn = "When scene starts"
        ),
        BrickTypeDef(
            typeId = "when_clone_started",
            category = BrickCategory.EVENT,
            shape = BrickShape.HAT,
            templateRu = "Когда начинает как клон \"{name}\"",
            templateEn = "When starts as clone \"{name}\"",
            params = listOf(
                BrickParamDef("name", "Имя клона", "Clone name", BrickParamType.TEXT, "Клон 1")
            )
        ),
        BrickTypeDef(
            typeId = "when_tapped",
            category = BrickCategory.EVENT,
            shape = BrickShape.HAT,
            templateRu = "При нажатии",
            templateEn = "When tapped"
        ),
        BrickTypeDef(
            typeId = "when_released",
            category = BrickCategory.EVENT,
            shape = BrickShape.HAT,
            templateRu = "При отпускании",
            templateEn = "When released"
        ),
        BrickTypeDef(
            typeId = "when_screen_tapped",
            category = BrickCategory.EVENT,
            shape = BrickShape.HAT,
            templateRu = "При нажатии на экран",
            templateEn = "When screen is tapped"
        ),
        BrickTypeDef(
            typeId = "when_screen_released",
            category = BrickCategory.EVENT,
            shape = BrickShape.HAT,
            templateRu = "При отпускании от экрана",
            templateEn = "When screen is released"
        ),
        BrickTypeDef(
            typeId = "when_screen_held",
            category = BrickCategory.EVENT,
            shape = BrickShape.HAT,
            templateRu = "При зажатии на {seconds} сек",
            templateEn = "When held for {seconds} s",
            params = listOf(
                BrickParamDef("seconds", "Секунд", "Seconds", BrickParamType.NUMBER, "1")
            )
        ),
        BrickTypeDef(
            typeId = "when_object_tapped",
            category = BrickCategory.EVENT,
            shape = BrickShape.HAT,
            templateRu = "При нажатии на «{target}»",
            templateEn = "When «{target}» is tapped",
            params = listOf(
                BrickParamDef("target", "Объект", "Object", BrickParamType.OBJECT, "Объект 1")
            )
        ),
        BrickTypeDef(
            typeId = "when_object_released",
            category = BrickCategory.EVENT,
            shape = BrickShape.HAT,
            templateRu = "При отпускании от «{target}»",
            templateEn = "When released from «{target}»",
            params = listOf(
                BrickParamDef("target", "Объект", "Object", BrickParamType.OBJECT, "Объект 1")
            )
        ),
        BrickTypeDef(
            typeId = "when_broadcast",
            category = BrickCategory.EVENT,
            shape = BrickShape.HAT,
            templateRu = "Когда получена функция {msg}",
            templateEn = "When function {msg} is received",
            params = listOf(
                BrickParamDef("msg", "Сообщение", "Message", BrickParamType.TEXT, "Привет")
            )
        ),
        BrickTypeDef(
            typeId = "when_condition",
            category = BrickCategory.EVENT,
            shape = BrickShape.HAT,
            templateRu = "Когда {cond} истинно",
            templateEn = "When {cond} becomes true",
            params = listOf(
                BrickParamDef("cond", "Условие", "Condition", BrickParamType.TEXT, "счёт > 0")
            )
        ),
        BrickTypeDef(
            typeId = "when_collides",
            category = BrickCategory.EVENT,
            shape = BrickShape.HAT,
            templateRu = "При столкновении с {target}",
            templateEn = "When colliding with {target}",
            params = listOf(
                BrickParamDef("target", "Объект", "Object", BrickParamType.TEXT, "Объект 2")
            )
        ),
        BrickTypeDef(
            typeId = "broadcast",
            category = BrickCategory.EVENT,
            shape = BrickShape.STACK,
            templateRu = "Отправить функцию {msg}",
            templateEn = "Broadcast function {msg}",
            params = listOf(
                BrickParamDef("msg", "Сообщение", "Message", BrickParamType.TEXT, "Привет")
            )
        ),
        BrickTypeDef(
            typeId = "broadcast_wait",
            category = BrickCategory.EVENT,
            shape = BrickShape.STACK,
            templateRu = "Отправить {msg} и ждать",
            templateEn = "Broadcast {msg} and wait",
            params = listOf(
                BrickParamDef("msg", "Сообщение", "Message", BrickParamType.TEXT, "Привет")
            )
        ),

        // ---------- Управление (Control) ----------
        BrickTypeDef(
            typeId = "wait",
            category = BrickCategory.CONTROL,
            shape = BrickShape.STACK,
            templateRu = "Ждать {sec} сек",
            templateEn = "Wait {sec} second(s)",
            params = listOf(
                BrickParamDef("sec", "Секунды", "Seconds", BrickParamType.NUMBER, "1")
            )
        ),
        BrickTypeDef(
            typeId = "repeat",
            category = BrickCategory.CONTROL,
            shape = BrickShape.CAP_START,
            templateRu = "Повторить {times} раз",
            templateEn = "Repeat {times} times",
            params = listOf(
                BrickParamDef("times", "Раз", "Times", BrickParamType.NUMBER, "10")
            ),
            autoCloseTypeId = "end_loop"
        ),
        BrickTypeDef(
            typeId = "forever",
            category = BrickCategory.CONTROL,
            shape = BrickShape.CAP_START,
            templateRu = "Всегда",
            templateEn = "Forever",
            autoCloseTypeId = "end_loop"
        ),
        BrickTypeDef(
            typeId = "if_cond",
            category = BrickCategory.CONTROL,
            shape = BrickShape.CAP_START,
            templateRu = "Если {cond} то",
            templateEn = "If {cond} is true then",
            params = listOf(
                BrickParamDef("cond", "Условие", "Condition", BrickParamType.TEXT, "счёт = 1")
            ),
            autoCloseTypeId = "end_if"
        ),
        BrickTypeDef(
            typeId = "if_else",
            category = BrickCategory.CONTROL,
            shape = BrickShape.CAP_START,
            templateRu = "Если {cond} то, иначе, конец",
            templateEn = "If {cond} then, else, end",
            params = listOf(
                BrickParamDef("cond", "Условие", "Condition", BrickParamType.TEXT, "счёт = 1")
            )
        ),
        BrickTypeDef(
            typeId = "else_branch",
            category = BrickCategory.CONTROL,
            shape = BrickShape.MID_BRANCH,
            templateRu = "Иначе",
            templateEn = "Else"
        ),
        BrickTypeDef(
            typeId = "end_loop",
            category = BrickCategory.CONTROL,
            shape = BrickShape.CAP_END,
            templateRu = "Конец цикла",
            templateEn = "End of loop"
        ),
        BrickTypeDef(
            typeId = "end_if",
            category = BrickCategory.CONTROL,
            shape = BrickShape.CAP_END,
            templateRu = "Конец если",
            templateEn = "End if"
        ),
        BrickTypeDef(
            typeId = "start_scene",
            category = BrickCategory.CONTROL,
            shape = BrickShape.STACK,
            templateRu = "Перейти на сцену {scene}",
            templateEn = "Go to scene {scene}",
            params = listOf(
                BrickParamDef("scene", "Сцена", "Scene", BrickParamType.SCENE, "Сцена 1")
            )
        ),
        BrickTypeDef(
            typeId = "stop_script",
            category = BrickCategory.CONTROL,
            shape = BrickShape.STACK,
            templateRu = "Стоп {mode}",
            templateEn = "Stop {mode}",
            params = listOf(
                BrickParamDef(
                    key = "mode",
                    labelRu = "Режим",
                    labelEn = "Mode",
                    type = BrickParamType.CHOICE,
                    defaultValue = "этот скрипт",
                    choicesRu = listOf("этот скрипт", "все скрипты", "другие скрипты"),
                    choicesEn = listOf("this script", "all scripts", "other scripts")
                )
            )
        ),
        BrickTypeDef(
            typeId = "clone_self",
            category = BrickCategory.CONTROL,
            shape = BrickShape.STACK,
            templateRu = "Клонировать меня \"{name}\"",
            templateEn = "Clone myself \"{name}\"",
            params = listOf(
                BrickParamDef("name", "Имя клона", "Clone name", BrickParamType.TEXT, "Клон 1")
            )
        ),

        // ---------- Движение (Motion — 2D) ----------
        BrickTypeDef(
            typeId = "place_at",
            category = BrickCategory.MOTION,
            shape = BrickShape.STACK,
            templateRu = "Поместить в X: {x} Y: {y}",
            templateEn = "Place at X: {x} Y: {y}",
            params = listOf(
                BrickParamDef("x", "X", "X", BrickParamType.NUMBER, "0"),
                BrickParamDef("y", "Y", "Y", BrickParamType.NUMBER, "0")
            ),
            sceneMode = BrickSceneMode.ONLY_2D
        ),
        BrickTypeDef(
            typeId = "set_x",
            category = BrickCategory.MOTION,
            shape = BrickShape.STACK,
            templateRu = "Задать X: {x}",
            templateEn = "Set X to {x}",
            params = listOf(
                BrickParamDef("x", "X", "X", BrickParamType.NUMBER, "0")
            ),
            sceneMode = BrickSceneMode.ONLY_2D
        ),
        BrickTypeDef(
            typeId = "set_y",
            category = BrickCategory.MOTION,
            shape = BrickShape.STACK,
            templateRu = "Задать Y: {y}",
            templateEn = "Set Y to {y}",
            params = listOf(
                BrickParamDef("y", "Y", "Y", BrickParamType.NUMBER, "0")
            ),
            sceneMode = BrickSceneMode.ONLY_2D
        ),
        BrickTypeDef(
            typeId = "change_x",
            category = BrickCategory.MOTION,
            shape = BrickShape.STACK,
            templateRu = "Изменить X на {dx}",
            templateEn = "Change X by {dx}",
            params = listOf(
                BrickParamDef("dx", "Значение X", "Delta X", BrickParamType.NUMBER, "10")
            ),
            sceneMode = BrickSceneMode.ONLY_2D
        ),
        BrickTypeDef(
            typeId = "change_y",
            category = BrickCategory.MOTION,
            shape = BrickShape.STACK,
            templateRu = "Изменить Y на {dy}",
            templateEn = "Change Y by {dy}",
            params = listOf(
                BrickParamDef("dy", "Значение Y", "Delta Y", BrickParamType.NUMBER, "10")
            ),
            sceneMode = BrickSceneMode.ONLY_2D
        ),
        BrickTypeDef(
            typeId = "move_steps",
            category = BrickCategory.MOTION,
            shape = BrickShape.STACK,
            templateRu = "Идти {steps} шагов",
            templateEn = "Move {steps} steps",
            params = listOf(
                BrickParamDef("steps", "Шаги", "Steps", BrickParamType.NUMBER, "10")
            ),
            sceneMode = BrickSceneMode.ONLY_2D
        ),
        BrickTypeDef(
            typeId = "turn_right",
            category = BrickCategory.MOTION,
            shape = BrickShape.STACK,
            templateRu = "Повернуть вправо на {deg}°",
            templateEn = "Turn right {deg}°",
            params = listOf(
                BrickParamDef("deg", "Градусы", "Degrees", BrickParamType.NUMBER, "15")
            ),
            sceneMode = BrickSceneMode.ONLY_2D
        ),
        BrickTypeDef(
            typeId = "turn_left",
            category = BrickCategory.MOTION,
            shape = BrickShape.STACK,
            templateRu = "Повернуть влево на {deg}°",
            templateEn = "Turn left {deg}°",
            params = listOf(
                BrickParamDef("deg", "Градусы", "Degrees", BrickParamType.NUMBER, "15")
            ),
            sceneMode = BrickSceneMode.ONLY_2D
        ),
        BrickTypeDef(
            typeId = "point_direction",
            category = BrickCategory.MOTION,
            shape = BrickShape.STACK,
            templateRu = "Задать направление {deg}°",
            templateEn = "Point in direction {deg}°",
            params = listOf(
                BrickParamDef("deg", "Градусы", "Degrees", BrickParamType.NUMBER, "90")
            ),
            sceneMode = BrickSceneMode.ONLY_2D
        ),
        BrickTypeDef(
            typeId = "glide",
            category = BrickCategory.MOTION,
            shape = BrickShape.STACK,
            templateRu = "Скользить {sec} сек в X: {x} Y: {y}",
            templateEn = "Glide {sec}s to X: {x} Y: {y}",
            params = listOf(
                BrickParamDef("sec", "Секунды", "Seconds", BrickParamType.NUMBER, "1"),
                BrickParamDef("x", "X", "X", BrickParamType.NUMBER, "0"),
                BrickParamDef("y", "Y", "Y", BrickParamType.NUMBER, "0")
            ),
            sceneMode = BrickSceneMode.ONLY_2D
        ),
        BrickTypeDef(
            typeId = "bounce_edge",
            category = BrickCategory.MOTION,
            shape = BrickShape.STACK,
            templateRu = "Если касается края — оттолкнуться",
            templateEn = "If on edge, bounce",
            sceneMode = BrickSceneMode.ONLY_2D
        ),

        // ---------- Образы (Looks) ----------
        BrickTypeDef(
            typeId = "set_look",
            category = BrickCategory.LOOKS,
            shape = BrickShape.STACK,
            templateRu = "Задать образ {look}",
            templateEn = "Switch to look {look}",
            params = listOf(
                BrickParamDef("look", "Образ", "Look", BrickParamType.LOOK, "Образ 1")
            )
        ),
        BrickTypeDef(
            typeId = "next_look",
            category = BrickCategory.LOOKS,
            shape = BrickShape.STACK,
            templateRu = "Следующий образ",
            templateEn = "Next look"
        ),
        BrickTypeDef(
            typeId = "show",
            category = BrickCategory.LOOKS,
            shape = BrickShape.STACK,
            templateRu = "Показать",
            templateEn = "Show"
        ),
        BrickTypeDef(
            typeId = "hide",
            category = BrickCategory.LOOKS,
            shape = BrickShape.STACK,
            templateRu = "Скрыть",
            templateEn = "Hide"
        ),
        BrickTypeDef(
            typeId = "set_size",
            category = BrickCategory.LOOKS,
            shape = BrickShape.STACK,
            templateRu = "Задать размер {size}%",
            templateEn = "Set size to {size}%",
            params = listOf(
                BrickParamDef("size", "Размер (%)", "Size (%)", BrickParamType.NUMBER, "100")
            )
        ),
        BrickTypeDef(
            typeId = "change_size",
            category = BrickCategory.LOOKS,
            shape = BrickShape.STACK,
            templateRu = "Изменить размер на {delta}%",
            templateEn = "Change size by {delta}%",
            params = listOf(
                BrickParamDef("delta", "Изменение (%)", "Delta (%)", BrickParamType.NUMBER, "10")
            )
        ),
        BrickTypeDef(
            typeId = "set_transparency",
            category = BrickCategory.LOOKS,
            shape = BrickShape.STACK,
            templateRu = "Задать прозрачность {alpha}%",
            templateEn = "Set transparency to {alpha}%",
            params = listOf(
                BrickParamDef("alpha", "Прозрачность (%)", "Transparency (%)", BrickParamType.NUMBER, "50")
            )
        ),
        BrickTypeDef(
            typeId = "change_transparency",
            category = BrickCategory.LOOKS,
            shape = BrickShape.STACK,
            templateRu = "Изменить прозрачность на {delta}%",
            templateEn = "Change transparency by {delta}%",
            params = listOf(
                BrickParamDef("delta", "Изменение (%)", "Delta (%)", BrickParamType.NUMBER, "10")
            )
        ),
        BrickTypeDef(
            typeId = "set_brightness",
            category = BrickCategory.LOOKS,
            shape = BrickShape.STACK,
            templateRu = "Задать яркость {brightness}%",
            templateEn = "Set brightness to {brightness}%",
            params = listOf(
                BrickParamDef("brightness", "Яркость (%)", "Brightness (%)", BrickParamType.NUMBER, "100")
            )
        ),
        BrickTypeDef(
            typeId = "change_brightness",
            category = BrickCategory.LOOKS,
            shape = BrickShape.STACK,
            templateRu = "Изменить яркость на {delta}%",
            templateEn = "Change brightness by {delta}%",
            params = listOf(
                BrickParamDef("delta", "Изменение (%)", "Delta (%)", BrickParamType.NUMBER, "10")
            )
        ),
        BrickTypeDef(
            typeId = "say_text",
            category = BrickCategory.LOOKS,
            shape = BrickShape.STACK,
            templateRu = "Сказать {text}",
            templateEn = "Say {text}",
            params = listOf(
                BrickParamDef("text", "Текст", "Text", BrickParamType.TEXT, "Привет!")
            )
        ),
        BrickTypeDef(
            typeId = "go_to_front_layer",
            category = BrickCategory.LOOKS,
            shape = BrickShape.STACK,
            templateRu = "На передний план",
            templateEn = "Go to front layer",
            sceneMode = BrickSceneMode.ONLY_2D
        ),
        BrickTypeDef(
            typeId = "go_to_back_layer",
            category = BrickCategory.LOOKS,
            shape = BrickShape.STACK,
            templateRu = "На задний план",
            templateEn = "Go to back layer",
            sceneMode = BrickSceneMode.ONLY_2D
        ),
        BrickTypeDef(
            typeId = "change_layer",
            category = BrickCategory.LOOKS,
            shape = BrickShape.STACK,
            templateRu = "Изменить слой на {delta}",
            templateEn = "Change layer by {delta}",
            params = listOf(
                BrickParamDef("delta", "Смещение слоя", "Layer delta", BrickParamType.NUMBER, "1")
            ),
            sceneMode = BrickSceneMode.ONLY_2D
        ),
        BrickTypeDef(
            typeId = "set_layer",
            category = BrickCategory.LOOKS,
            shape = BrickShape.STACK,
            templateRu = "Задать слой {layer}",
            templateEn = "Set layer to {layer}",
            params = listOf(
                BrickParamDef("layer", "Слой", "Layer", BrickParamType.NUMBER, "0")
            ),
            sceneMode = BrickSceneMode.ONLY_2D
        ),
        BrickTypeDef(
            typeId = "set_sky",
            category = BrickCategory.LOOKS,
            shape = BrickShape.STACK,
            templateRu = "Задать небо {mode}: {color} / {image}",
            templateEn = "Set sky {mode}: {color} / {image}",
            params = listOf(
                BrickParamDef(
                    key = "mode",
                    labelRu = "Режим",
                    labelEn = "Mode",
                    type = BrickParamType.CHOICE,
                    defaultValue = "цвет",
                    choicesRu = listOf("цвет", "изображение"),
                    choicesEn = listOf("color", "image")
                ),
                BrickParamDef(
                    key = "color",
                    labelRu = "Цвет",
                    labelEn = "Color",
                    type = BrickParamType.CHOICE,
                    defaultValue = "небо",
                    choicesRu = listOf(
                        "небо", "закат", "ночь", "голубой", "синий", "белый",
                        "красный", "зелёный", "жёлтый", "оранжевый", "фиолетовый",
                        "розовый", "серый", "чёрный"
                    ),
                    choicesEn = listOf(
                        "sky", "sunset", "night", "cyan", "blue", "white",
                        "red", "green", "yellow", "orange", "purple",
                        "pink", "gray", "black"
                    )
                ),
                BrickParamDef("image", "Изображение", "Image", BrickParamType.LOOK, "Образ 1")
            )
        ),
        BrickTypeDef(
            typeId = "set_background",
            category = BrickCategory.LOOKS,
            shape = BrickShape.STACK,
            templateRu = "Задать цвет фона {color}",
            templateEn = "Set background color {color}",
            params = listOf(
                BrickParamDef("color", "Цвет", "Color", BrickParamType.TEXT, "#000000")
            )
        ),

        // ---------- Звуки (Sound) ----------
        BrickTypeDef(
            typeId = "play_sound",
            category = BrickCategory.SOUND,
            shape = BrickShape.STACK,
            templateRu = "Воспроизвести {sound}",
            templateEn = "Start sound {sound}",
            params = listOf(
                BrickParamDef("sound", "Звук", "Sound", BrickParamType.SOUND, "звук")
            )
        ),
        BrickTypeDef(
            typeId = "stop_sounds",
            category = BrickCategory.SOUND,
            shape = BrickShape.STACK,
            templateRu = "Остановить все звуки",
            templateEn = "Stop all sounds"
        ),
        BrickTypeDef(
            typeId = "set_volume",
            category = BrickCategory.SOUND,
            shape = BrickShape.STACK,
            templateRu = "Задать громкость {vol}%",
            templateEn = "Set volume to {vol}%",
            params = listOf(
                BrickParamDef("vol", "Громкость (%)", "Volume (%)", BrickParamType.NUMBER, "100")
            )
        ),
        BrickTypeDef(
            typeId = "change_volume",
            category = BrickCategory.SOUND,
            shape = BrickShape.STACK,
            templateRu = "Изменить громкость на {delta}%",
            templateEn = "Change volume by {delta}%",
            params = listOf(
                BrickParamDef("delta", "Изменение (%)", "Delta (%)", BrickParamType.NUMBER, "-10")
            )
        ),

        // ---------- Данные (Data): Переменные и Текст ----------
        BrickTypeDef(
            typeId = "set_var",
            category = BrickCategory.DATA,
            shape = BrickShape.STACK,
            templateRu = "Задать {name} = {value}",
            templateEn = "Set {name} to {value}",
            params = listOf(
                BrickParamDef("name", "Переменная", "Variable", BrickParamType.VARIABLE, "счёт"),
                BrickParamDef("value", "Значение", "Value", BrickParamType.TEXT, "0")
            ),
            subcategory = BrickSubcategory.VARIABLES
        ),
        BrickTypeDef(
            typeId = "change_var",
            category = BrickCategory.DATA,
            shape = BrickShape.STACK,
            templateRu = "Изменить {name} на {delta}",
            templateEn = "Change {name} by {delta}",
            params = listOf(
                BrickParamDef("name", "Переменная", "Variable", BrickParamType.VARIABLE, "счёт"),
                BrickParamDef("delta", "Значение", "Delta", BrickParamType.NUMBER, "1")
            ),
            subcategory = BrickSubcategory.VARIABLES
        ),
        BrickTypeDef(
            typeId = "show_var",
            category = BrickCategory.DATA,
            shape = BrickShape.STACK,
            templateRu = "Показать переменную {name} в X: {x} Y: {y}",
            templateEn = "Show variable {name} at X: {x} Y: {y}",
            params = listOf(
                BrickParamDef("name", "Переменная", "Variable", BrickParamType.VARIABLE, "счёт"),
                BrickParamDef("x", "X", "X", BrickParamType.NUMBER, "0"),
                BrickParamDef("y", "Y", "Y", BrickParamType.NUMBER, "200")
            ),
            subcategory = BrickSubcategory.VARIABLES
        ),
        BrickTypeDef(
            typeId = "hide_var",
            category = BrickCategory.DATA,
            shape = BrickShape.STACK,
            templateRu = "Скрыть переменную {name}",
            templateEn = "Hide variable {name}",
            params = listOf(
                BrickParamDef("name", "Переменная", "Variable", BrickParamType.VARIABLE, "счёт")
            ),
            subcategory = BrickSubcategory.VARIABLES
        ),
        BrickTypeDef(
            typeId = "set_var_pos",
            category = BrickCategory.DATA,
            shape = BrickShape.STACK,
            templateRu = "Позиция {name} X: {x} Y: {y}",
            templateEn = "Position of {name} X: {x} Y: {y}",
            params = listOf(
                BrickParamDef("name", "Переменная", "Variable", BrickParamType.VARIABLE, "счёт"),
                BrickParamDef("x", "X", "X", BrickParamType.NUMBER, "0"),
                BrickParamDef("y", "Y", "Y", BrickParamType.NUMBER, "200")
            ),
            subcategory = BrickSubcategory.VARIABLES
        ),
        BrickTypeDef(
            typeId = "set_var_size",
            category = BrickCategory.DATA,
            shape = BrickShape.STACK,
            templateRu = "Размер {name} = {size}",
            templateEn = "Size of {name} = {size}",
            params = listOf(
                BrickParamDef("name", "Переменная", "Variable", BrickParamType.VARIABLE, "счёт"),
                BrickParamDef("size", "Размер", "Size", BrickParamType.NUMBER, "28")
            ),
            subcategory = BrickSubcategory.VARIABLES
        ),
        BrickTypeDef(
            typeId = "set_var_font",
            category = BrickCategory.DATA,
            shape = BrickShape.STACK,
            templateRu = "Шрифт {name} = {font}",
            templateEn = "Font of {name} = {font}",
            params = listOf(
                BrickParamDef("name", "Переменная", "Variable", BrickParamType.VARIABLE, "счёт"),
                BrickParamDef("font", "Шрифт", "Font", BrickParamType.FONT, "По умолчанию")
            ),
            subcategory = BrickSubcategory.VARIABLES
        ),
        BrickTypeDef(
            typeId = "set_var_color",
            category = BrickCategory.DATA,
            shape = BrickShape.STACK,
            templateRu = "Цвет {name} = {color}",
            templateEn = "Color of {name} = {color}",
            params = listOf(
                BrickParamDef("name", "Переменная", "Variable", BrickParamType.VARIABLE, "счёт"),
                BrickParamDef("color", "Цвет", "Color", BrickParamType.TEXT, "#FFFFFF")
            ),
            subcategory = BrickSubcategory.VARIABLES
        ),
        BrickTypeDef(
            typeId = "set_text",
            category = BrickCategory.DATA,
            shape = BrickShape.STACK,
            templateRu = "Задать текст {target}: {text}",
            templateEn = "Set text {target}: {text}",
            params = listOf(
                BrickParamDef("target", "Имя", "Name", BrickParamType.TEXT, "текст1"),
                BrickParamDef("text", "Текст", "Text", BrickParamType.TEXT, "Текст")
            ),
            subcategory = BrickSubcategory.TEXT
        ),
        BrickTypeDef(
            typeId = "change_text",
            category = BrickCategory.DATA,
            shape = BrickShape.STACK,
            templateRu = "Добавить к тексту {target}: {text}",
            templateEn = "Append to text {target}: {text}",
            params = listOf(
                BrickParamDef("target", "Имя", "Name", BrickParamType.TEXT, "текст1"),
                BrickParamDef("text", "Текст", "Text", BrickParamType.TEXT, "!")
            ),
            subcategory = BrickSubcategory.TEXT
        ),
        BrickTypeDef(
            typeId = "show_text",
            category = BrickCategory.DATA,
            shape = BrickShape.STACK,
            templateRu = "Показать текст {target} в X: {x} Y: {y}",
            templateEn = "Show text {target} at X: {x} Y: {y}",
            params = listOf(
                BrickParamDef("target", "Имя", "Name", BrickParamType.TEXT, "текст1"),
                BrickParamDef("x", "X", "X", BrickParamType.NUMBER, "0"),
                BrickParamDef("y", "Y", "Y", BrickParamType.NUMBER, "200")
            ),
            subcategory = BrickSubcategory.TEXT
        ),
        BrickTypeDef(
            typeId = "hide_text",
            category = BrickCategory.DATA,
            shape = BrickShape.STACK,
            templateRu = "Скрыть текст {target}",
            templateEn = "Hide text {target}",
            params = listOf(
                BrickParamDef("target", "Имя", "Name", BrickParamType.TEXT, "текст1")
            ),
            subcategory = BrickSubcategory.TEXT
        ),
        BrickTypeDef(
            typeId = "set_text_pos",
            category = BrickCategory.DATA,
            shape = BrickShape.STACK,
            templateRu = "Позиция текста {target} X: {x} Y: {y}",
            templateEn = "Position of text {target} X: {x} Y: {y}",
            params = listOf(
                BrickParamDef("target", "Имя", "Name", BrickParamType.TEXT, "текст1"),
                BrickParamDef("x", "X", "X", BrickParamType.NUMBER, "0"),
                BrickParamDef("y", "Y", "Y", BrickParamType.NUMBER, "200")
            ),
            subcategory = BrickSubcategory.TEXT
        ),
        BrickTypeDef(
            typeId = "set_text_size",
            category = BrickCategory.DATA,
            shape = BrickShape.STACK,
            templateRu = "Размер текста {target} = {size}",
            templateEn = "Size of text {target} = {size}",
            params = listOf(
                BrickParamDef("target", "Имя", "Name", BrickParamType.TEXT, "текст1"),
                BrickParamDef("size", "Размер", "Size", BrickParamType.NUMBER, "28")
            ),
            subcategory = BrickSubcategory.TEXT
        ),
        BrickTypeDef(
            typeId = "set_text_font",
            category = BrickCategory.DATA,
            shape = BrickShape.STACK,
            templateRu = "Шрифт текста {target} = {font}",
            templateEn = "Font of text {target} = {font}",
            params = listOf(
                BrickParamDef("target", "Имя", "Name", BrickParamType.TEXT, "текст1"),
                BrickParamDef("font", "Шрифт", "Font", BrickParamType.FONT, "По умолчанию")
            ),
            subcategory = BrickSubcategory.TEXT
        ),
        BrickTypeDef(
            typeId = "set_text_color",
            category = BrickCategory.DATA,
            shape = BrickShape.STACK,
            templateRu = "Цвет текста {target} = {color}",
            templateEn = "Color of text {target} = {color}",
            params = listOf(
                BrickParamDef("target", "Имя", "Name", BrickParamType.TEXT, "текст1"),
                BrickParamDef("color", "Цвет", "Color", BrickParamType.TEXT, "#FFFFFF")
            ),
            subcategory = BrickSubcategory.TEXT
        ),

        // ---------- 3D и Камера ----------
        BrickTypeDef(
            typeId = "set_pos_3d",
            category = BrickCategory.THREE_D,
            shape = BrickShape.STACK,
            templateRu = "Позиция 3D X: {x} Y: {y} Z: {z}",
            templateEn = "Set 3D position X: {x} Y: {y} Z: {z}",
            params = listOf(
                BrickParamDef("x", "X", "X", BrickParamType.NUMBER, "0"),
                BrickParamDef("y", "Y", "Y", BrickParamType.NUMBER, "0"),
                BrickParamDef("z", "Z", "Z", BrickParamType.NUMBER, "0")
            ),
            subcategory = BrickSubcategory.TRANSFORM
        ),
        BrickTypeDef(
            typeId = "change_pos_3d",
            category = BrickCategory.THREE_D,
            shape = BrickShape.STACK,
            templateRu = "Сдвинуть 3D X: {dx} Y: {dy} Z: {dz}",
            templateEn = "Move 3D by X: {dx} Y: {dy} Z: {dz}",
            params = listOf(
                BrickParamDef("dx", "dX", "dX", BrickParamType.NUMBER, "10"),
                BrickParamDef("dy", "dY", "dY", BrickParamType.NUMBER, "0"),
                BrickParamDef("dz", "dZ", "dZ", BrickParamType.NUMBER, "0")
            ),
            subcategory = BrickSubcategory.TRANSFORM
        ),
        BrickTypeDef(
            typeId = "glide_3d",
            category = BrickCategory.THREE_D,
            shape = BrickShape.STACK,
            templateRu = "Скользить 3D {sec} сек в X: {x} Y: {y} Z: {z}",
            templateEn = "Glide 3D {sec}s to X: {x} Y: {y} Z: {z}",
            params = listOf(
                BrickParamDef("sec", "Секунды", "Seconds", BrickParamType.NUMBER, "1"),
                BrickParamDef("x", "X", "X", BrickParamType.NUMBER, "0"),
                BrickParamDef("y", "Y", "Y", BrickParamType.NUMBER, "0"),
                BrickParamDef("z", "Z", "Z", BrickParamType.NUMBER, "0")
            ),
            subcategory = BrickSubcategory.TRANSFORM
        ),
        BrickTypeDef(
            typeId = "set_rotation_3d",
            category = BrickCategory.THREE_D,
            shape = BrickShape.STACK,
            templateRu = "Задать поворот X: {rx}° Y: {ry}° Z: {rz}°",
            templateEn = "Set rotation X: {rx}° Y: {ry}° Z: {rz}°",
            params = listOf(
                BrickParamDef("rx", "X (°)", "X (°)", BrickParamType.NUMBER, "0"),
                BrickParamDef("ry", "Y (°)", "Y (°)", BrickParamType.NUMBER, "0"),
                BrickParamDef("rz", "Z (°)", "Z (°)", BrickParamType.NUMBER, "0")
            ),
            subcategory = BrickSubcategory.TRANSFORM
        ),
        BrickTypeDef(
            typeId = "rotate_3d",
            category = BrickCategory.THREE_D,
            shape = BrickShape.STACK,
            templateRu = "Повернуть 3D X: {rx}° Y: {ry}° Z: {rz}°",
            templateEn = "Rotate 3D X: {rx}° Y: {ry}° Z: {rz}°",
            params = listOf(
                BrickParamDef("rx", "X (°)", "X (°)", BrickParamType.NUMBER, "0"),
                BrickParamDef("ry", "Y (°)", "Y (°)", BrickParamType.NUMBER, "15"),
                BrickParamDef("rz", "Z (°)", "Z (°)", BrickParamType.NUMBER, "0")
            ),
            subcategory = BrickSubcategory.TRANSFORM
        ),
        BrickTypeDef(
            typeId = "rotate_x",
            category = BrickCategory.THREE_D,
            shape = BrickShape.STACK,
            templateRu = "Повернуть по X на {deg}°",
            templateEn = "Rotate X by {deg}°",
            params = listOf(
                BrickParamDef("deg", "Градусы", "Degrees", BrickParamType.NUMBER, "15")
            ),
            subcategory = BrickSubcategory.TRANSFORM
        ),
        BrickTypeDef(
            typeId = "rotate_y",
            category = BrickCategory.THREE_D,
            shape = BrickShape.STACK,
            templateRu = "Повернуть по Y на {deg}°",
            templateEn = "Rotate Y by {deg}°",
            params = listOf(
                BrickParamDef("deg", "Градусы", "Degrees", BrickParamType.NUMBER, "15")
            ),
            subcategory = BrickSubcategory.TRANSFORM
        ),
        BrickTypeDef(
            typeId = "rotate_z",
            category = BrickCategory.THREE_D,
            shape = BrickShape.STACK,
            templateRu = "Повернуть по Z на {deg}°",
            templateEn = "Rotate Z by {deg}°",
            params = listOf(
                BrickParamDef("deg", "Градусы", "Degrees", BrickParamType.NUMBER, "15")
            ),
            subcategory = BrickSubcategory.TRANSFORM
        ),
        BrickTypeDef(
            typeId = "look_at_object",
            category = BrickCategory.THREE_D,
            shape = BrickShape.STACK,
            templateRu = "Повернуться к {target}",
            templateEn = "Look at {target}",
            params = listOf(
                BrickParamDef("target", "Объект", "Object", BrickParamType.OBJECT, "Объект 1")
            ),
            subcategory = BrickSubcategory.TRANSFORM
        ),
        BrickTypeDef(
            typeId = "set_camera_pos",
            category = BrickCategory.THREE_D,
            shape = BrickShape.STACK,
            templateRu = "Камера позиция X: {x} Y: {y} Z: {z}",
            templateEn = "Set camera X: {x} Y: {y} Z: {z}",
            params = listOf(
                BrickParamDef("x", "X", "X", BrickParamType.NUMBER, "0"),
                BrickParamDef("y", "Y", "Y", BrickParamType.NUMBER, "150"),
                BrickParamDef("z", "Z", "Z", BrickParamType.NUMBER, "600")
            ),
            subcategory = BrickSubcategory.CAMERA
        ),
        BrickTypeDef(
            typeId = "move_camera",
            category = BrickCategory.THREE_D,
            shape = BrickShape.STACK,
            templateRu = "Сдвинуть камеру X: {dx} Y: {dy} Z: {dz}",
            templateEn = "Move camera by X: {dx} Y: {dy} Z: {dz}",
            params = listOf(
                BrickParamDef("dx", "dX", "dX", BrickParamType.NUMBER, "0"),
                BrickParamDef("dy", "dY", "dY", BrickParamType.NUMBER, "0"),
                BrickParamDef("dz", "dZ", "dZ", BrickParamType.NUMBER, "-20")
            ),
            subcategory = BrickSubcategory.CAMERA
        ),
        BrickTypeDef(
            typeId = "camera_look_at",
            category = BrickCategory.THREE_D,
            shape = BrickShape.STACK,
            templateRu = "Камера смотрит в X: {x} Y: {y} Z: {z}",
            templateEn = "Camera look at X: {x} Y: {y} Z: {z}",
            params = listOf(
                BrickParamDef("x", "X", "X", BrickParamType.NUMBER, "0"),
                BrickParamDef("y", "Y", "Y", BrickParamType.NUMBER, "0"),
                BrickParamDef("z", "Z", "Z", BrickParamType.NUMBER, "0")
            ),
            subcategory = BrickSubcategory.CAMERA
        ),
        BrickTypeDef(
            typeId = "rotate_camera",
            category = BrickCategory.THREE_D,
            shape = BrickShape.STACK,
            templateRu = "Повернуть камеру X: {pitch}° Y: {yaw}°",
            templateEn = "Rotate camera Pitch: {pitch}° Yaw: {yaw}°",
            params = listOf(
                BrickParamDef("pitch", "Наклон (°)", "Pitch (°)", BrickParamType.NUMBER, "0"),
                BrickParamDef("yaw", "Поворот (°)", "Yaw (°)", BrickParamType.NUMBER, "15")
            ),
            subcategory = BrickSubcategory.CAMERA
        ),
        BrickTypeDef(
            typeId = "camera_touch_rotate",
            category = BrickCategory.THREE_D,
            shape = BrickShape.STACK,
            templateRu = "Поворот камеры пальцем: {mode} чувств. {speed}",
            templateEn = "Touch rotate camera: {mode} sens. {speed}",
            params = listOf(
                BrickParamDef(
                    key = "mode",
                    labelRu = "Режим",
                    labelEn = "Mode",
                    type = BrickParamType.CHOICE,
                    defaultValue = "включить",
                    choicesRu = listOf("включить", "выключить"),
                    choicesEn = listOf("on", "off")
                ),
                BrickParamDef("speed", "Чувствительность", "Sensitivity", BrickParamType.NUMBER, "0.35")
            ),
            subcategory = BrickSubcategory.CAMERA
        ),
        BrickTypeDef(
            typeId = "set_camera_fov",
            category = BrickCategory.THREE_D,
            shape = BrickShape.STACK,
            templateRu = "Угол обзора камеры {fov}°",
            templateEn = "Set camera FOV {fov}°",
            params = listOf(
                BrickParamDef("fov", "FOV (°)", "FOV (°)", BrickParamType.NUMBER, "60")
            ),
            subcategory = BrickSubcategory.CAMERA
        ),
        BrickTypeDef(
            typeId = "camera_follow_object",
            category = BrickCategory.THREE_D,
            shape = BrickShape.STACK,
            templateRu = "Привязать камеру к {target} ({viewMode}) X: {ox} Y: {oy} Z: {oz}",
            templateEn = "Attach camera to {target} ({viewMode}) X: {ox} Y: {oy} Z: {oz}",
            params = listOf(
                BrickParamDef("target", "Объект", "Object", BrickParamType.OBJECT, "Объект 1"),
                BrickParamDef(
                    key = "viewMode",
                    labelRu = "Вид камеры",
                    labelEn = "Camera view",
                    type = BrickParamType.CHOICE,
                    defaultValue = "от третьего лица",
                    choicesRu = listOf("от третьего лица", "от первого лица", "от второго лица"),
                    choicesEn = listOf("third person", "first person", "second person")
                ),
                BrickParamDef("ox", "Смещение X", "Offset X", BrickParamType.NUMBER, "0"),
                BrickParamDef("oy", "Смещение Y", "Offset Y", BrickParamType.NUMBER, "150"),
                BrickParamDef("oz", "Смещение Z", "Offset Z", BrickParamType.NUMBER, "600")
            ),
            subcategory = BrickSubcategory.CAMERA
        ),
        BrickTypeDef(
            typeId = "camera_unfollow",
            category = BrickCategory.THREE_D,
            shape = BrickShape.STACK,
            templateRu = "Отвязать камеру от объекта",
            templateEn = "Detach camera from object",
            subcategory = BrickSubcategory.CAMERA
        ),
        BrickTypeDef(
            typeId = "reset_camera",
            category = BrickCategory.THREE_D,
            shape = BrickShape.STACK,
            templateRu = "Сбросить камеру",
            templateEn = "Reset camera",
            subcategory = BrickSubcategory.CAMERA
        ),
        BrickTypeDef(
            typeId = "set_object_size",
            category = BrickCategory.THREE_D,
            shape = BrickShape.STACK,
            templateRu = "Размер {target} X: {sx}% Y: {sy}% Z: {sz}%",
            templateEn = "Size of {target} X: {sx}% Y: {sy}% Z: {sz}%",
            params = listOf(
                BrickParamDef("target", "Объект", "Object", BrickParamType.OBJECT, "Объект 1"),
                BrickParamDef("sx", "Ширина (%)", "Width (%)", BrickParamType.NUMBER, "100"),
                BrickParamDef("sy", "Высота (%)", "Height (%)", BrickParamType.NUMBER, "100"),
                BrickParamDef("sz", "Глубина (%)", "Depth (%)", BrickParamType.NUMBER, "100")
            ),
            subcategory = BrickSubcategory.SIZE_COLOR
        ),
        BrickTypeDef(
            typeId = "set_scale_xyz",
            category = BrickCategory.THREE_D,
            shape = BrickShape.STACK,
            templateRu = "Пропорции X: {sx}% Y: {sy}% Z: {sz}%",
            templateEn = "Scale X: {sx}% Y: {sy}% Z: {sz}%",
            params = listOf(
                BrickParamDef("sx", "Ширина (%)", "Width (%)", BrickParamType.NUMBER, "100"),
                BrickParamDef("sy", "Высота (%)", "Height (%)", BrickParamType.NUMBER, "100"),
                BrickParamDef("sz", "Глубина (%)", "Depth (%)", BrickParamType.NUMBER, "100")
            ),
            subcategory = BrickSubcategory.SIZE_COLOR
        ),
        BrickTypeDef(
            typeId = "change_scale_xyz",
            category = BrickCategory.THREE_D,
            shape = BrickShape.STACK,
            templateRu = "Изменить размер на X: {dx}% Y: {dy}% Z: {dz}%",
            templateEn = "Change size by X: {dx}% Y: {dy}% Z: {dz}%",
            params = listOf(
                BrickParamDef("dx", "Изменение X (%)", "Delta X (%)", BrickParamType.NUMBER, "10"),
                BrickParamDef("dy", "Изменение Y (%)", "Delta Y (%)", BrickParamType.NUMBER, "10"),
                BrickParamDef("dz", "Изменение Z (%)", "Delta Z (%)", BrickParamType.NUMBER, "10")
            ),
            subcategory = BrickSubcategory.SIZE_COLOR
        ),
        BrickTypeDef(
            typeId = "set_object_color",
            category = BrickCategory.THREE_D,
            shape = BrickShape.STACK,
            templateRu = "Цвет {target}: {color}",
            templateEn = "Color of {target}: {color}",
            params = listOf(
                BrickParamDef("target", "Объект", "Object", BrickParamType.OBJECT, "фигура1"),
                BrickParamDef(
                    key = "color",
                    labelRu = "Цвет",
                    labelEn = "Color",
                    type = BrickParamType.CHOICE,
                    defaultValue = "белый",
                    choicesRu = listOf("белый", "красный", "синий", "зелёный", "жёлтый", "оранжевый", "фиолетовый", "розовый", "голубой", "серый", "чёрный"),
                    choicesEn = listOf("white", "red", "blue", "green", "yellow", "orange", "purple", "pink", "cyan", "gray", "black")
                )
            ),
            subcategory = BrickSubcategory.SIZE_COLOR
        ),

        // ---------- Текстовые поля (Text Fields) ----------
        BrickTypeDef(
            typeId = "create_textfield",
            category = BrickCategory.TEXT_FIELDS,
            shape = BrickShape.STACK,
            templateRu = "Поле ввода {name} X: {x} Y: {y} Ш: {w} В: {h}",
            templateEn = "Text field {name} X: {x} Y: {y} W: {w} H: {h}",
            params = listOf(
                BrickParamDef("name", "Имя поля", "Field name", BrickParamType.TEXT, "поле1"),
                BrickParamDef("x", "X", "X", BrickParamType.NUMBER, "0"),
                BrickParamDef("y", "Y", "Y", BrickParamType.NUMBER, "0"),
                BrickParamDef("w", "Ширина", "Width", BrickParamType.NUMBER, "220"),
                BrickParamDef("h", "Высота", "Height", BrickParamType.NUMBER, "52")
            )
        ),
        BrickTypeDef(
            typeId = "set_textfield_placeholder",
            category = BrickCategory.TEXT_FIELDS,
            shape = BrickShape.STACK,
            templateRu = "Подсказка поля {name}: {text}",
            templateEn = "Placeholder of {name}: {text}",
            params = listOf(
                BrickParamDef("name", "Имя поля", "Field name", BrickParamType.TEXT, "поле1"),
                BrickParamDef("text", "Подсказка", "Placeholder", BrickParamType.TEXT, "Введите текст...")
            )
        ),
        BrickTypeDef(
            typeId = "set_textfield_text",
            category = BrickCategory.TEXT_FIELDS,
            shape = BrickShape.STACK,
            templateRu = "Задать текст поля {name}: {text}",
            templateEn = "Set text of field {name}: {text}",
            params = listOf(
                BrickParamDef("name", "Имя поля", "Field name", BrickParamType.TEXT, "поле1"),
                BrickParamDef("text", "Текст", "Text", BrickParamType.TEXT, "")
            )
        ),
        BrickTypeDef(
            typeId = "get_textfield_text",
            category = BrickCategory.TEXT_FIELDS,
            shape = BrickShape.STACK,
            templateRu = "Записать поле {name} в {var}",
            templateEn = "Store field {name} into {var}",
            params = listOf(
                BrickParamDef("name", "Имя поля", "Field name", BrickParamType.TEXT, "поле1"),
                BrickParamDef("var", "Переменная", "Variable", BrickParamType.VARIABLE, "текст")
            )
        ),
        BrickTypeDef(
            typeId = "remove_textfield",
            category = BrickCategory.TEXT_FIELDS,
            shape = BrickShape.STACK,
            templateRu = "Скрыть поле ввода {name}",
            templateEn = "Hide text field {name}",
            params = listOf(
                BrickParamDef("name", "Имя поля", "Field name", BrickParamType.TEXT, "поле1")
            )
        ),

        // ---------- Джойстик (Joystick) ----------
        BrickTypeDef(
            typeId = "show_joystick",
            category = BrickCategory.JOYSTICK,
            shape = BrickShape.STACK,
            templateRu = "Джойстик {name} X: {x} Y: {y} размер {size}",
            templateEn = "Joystick {name} X: {x} Y: {y} size {size}",
            params = listOf(
                BrickParamDef("name", "Имя", "Name", BrickParamType.TEXT, "joy1"),
                BrickParamDef("x", "X", "X", BrickParamType.NUMBER, "-110"),
                BrickParamDef("y", "Y", "Y", BrickParamType.NUMBER, "-200"),
                BrickParamDef("size", "Размер", "Size", BrickParamType.NUMBER, "120")
            )
        ),
        BrickTypeDef(
            typeId = "hide_joystick",
            category = BrickCategory.JOYSTICK,
            shape = BrickShape.STACK,
            templateRu = "Скрыть джойстик {name}",
            templateEn = "Hide joystick {name}",
            params = listOf(
                BrickParamDef("name", "Имя", "Name", BrickParamType.TEXT, "joy1")
            )
        ),
        BrickTypeDef(
            typeId = "bind_joystick_var",
            category = BrickCategory.JOYSTICK,
            shape = BrickShape.STACK,
            templateRu = "Джойстик {name} {axis} в {var}",
            templateEn = "Joystick {name} {axis} to {var}",
            params = listOf(
                BrickParamDef("name", "Имя", "Name", BrickParamType.TEXT, "joy1"),
                BrickParamDef(
                    key = "axis",
                    labelRu = "Ось",
                    labelEn = "Axis",
                    type = BrickParamType.CHOICE,
                    defaultValue = "X",
                    choicesRu = listOf("X", "Y", "угол", "сила"),
                    choicesEn = listOf("X", "Y", "angle", "power")
                ),
                BrickParamDef("var", "Переменная", "Variable", BrickParamType.VARIABLE, "jx")
            )
        ),
        BrickTypeDef(
            typeId = "move_with_joystick",
            category = BrickCategory.JOYSTICK,
            shape = BrickShape.STACK,
            templateRu = "Двигать джойстиком {name} скорость {speed}",
            templateEn = "Move with joystick {name} speed {speed}",
            params = listOf(
                BrickParamDef("name", "Имя", "Name", BrickParamType.TEXT, "joy1"),
                BrickParamDef("speed", "Скорость", "Speed", BrickParamType.NUMBER, "220")
            )
        ),
        BrickTypeDef(
            typeId = "bind_joystick_object",
            category = BrickCategory.JOYSTICK,
            shape = BrickShape.STACK,
            templateRu = "Привязать джойстик {name} к {target} скорость {speed}",
            templateEn = "Bind joystick {name} to {target} speed {speed}",
            params = listOf(
                BrickParamDef("name", "Имя", "Name", BrickParamType.TEXT, "joy1"),
                BrickParamDef("target", "Объект", "Object", BrickParamType.OBJECT, "Объект 1"),
                BrickParamDef("speed", "Скорость", "Speed", BrickParamType.NUMBER, "220")
            )
        ),
        BrickTypeDef(
            typeId = "set_joystick_texture",
            category = BrickCategory.JOYSTICK,
            shape = BrickShape.STACK,
            templateRu = "Текстура джойстика {name} {part}: {texture}",
            templateEn = "Joystick {name} {part} texture: {texture}",
            params = listOf(
                BrickParamDef("name", "Имя", "Name", BrickParamType.TEXT, "joy1"),
                BrickParamDef(
                    key = "part",
                    labelRu = "Часть",
                    labelEn = "Part",
                    type = BrickParamType.CHOICE,
                    defaultValue = "фон",
                    choicesRu = listOf("фон", "стик"),
                    choicesEn = listOf("base", "knob")
                ),
                BrickParamDef("texture", "Текстура", "Texture", BrickParamType.LOOK, "Образ 1")
            )
        ),

        // ---------- Видео ----------
        BrickTypeDef(
            typeId = "play_video",
            category = BrickCategory.VIDEO,
            shape = BrickShape.STACK,
            templateRu = "Воспроизвести видео {video}",
            templateEn = "Play video {video}",
            params = listOf(
                BrickParamDef("video", "Видео", "Video", BrickParamType.VIDEO, "видео")
            )
        ),
        BrickTypeDef(
            typeId = "set_video_pos",
            category = BrickCategory.VIDEO,
            shape = BrickShape.STACK,
            templateRu = "Область видео X: {x} Y: {y} Ш: {w} В: {h}",
            templateEn = "Video rect X: {x} Y: {y} W: {w} H: {h}",
            params = listOf(
                BrickParamDef("x", "X", "X", BrickParamType.NUMBER, "0"),
                BrickParamDef("y", "Y", "Y", BrickParamType.NUMBER, "0"),
                BrickParamDef("w", "Ширина", "Width", BrickParamType.NUMBER, "320"),
                BrickParamDef("h", "Высота", "Height", BrickParamType.NUMBER, "180")
            )
        ),
        BrickTypeDef(
            typeId = "set_video_fullscreen",
            category = BrickCategory.VIDEO,
            shape = BrickShape.STACK,
            templateRu = "Видео на весь экран: {mode}",
            templateEn = "Video fullscreen: {mode}",
            params = listOf(
                BrickParamDef(
                    key = "mode",
                    labelRu = "Режим",
                    labelEn = "Mode",
                    type = BrickParamType.CHOICE,
                    defaultValue = "да",
                    choicesRu = listOf("да", "нет"),
                    choicesEn = listOf("yes", "no")
                )
            )
        ),
        BrickTypeDef(
            typeId = "stop_video",
            category = BrickCategory.VIDEO,
            shape = BrickShape.STACK,
            templateRu = "Остановить видео",
            templateEn = "Stop video"
        ),

        // ---------- Физика ----------
        BrickTypeDef(
            typeId = "enable_physics",
            category = BrickCategory.PHYSICS,
            shape = BrickShape.STACK,
            templateRu = "Включить физику для {target} ({type})",
            templateEn = "Enable physics for {target} ({type})",
            params = listOf(
                BrickParamDef("target", "Объект", "Object", BrickParamType.OBJECT, "Себя"),
                BrickParamDef(
                    key = "type",
                    labelRu = "Тип тела",
                    labelEn = "Body type",
                    type = BrickParamType.CHOICE,
                    defaultValue = "динамический",
                    choicesRu = listOf("динамический", "статический"),
                    choicesEn = listOf("dynamic", "static")
                )
            )
        ),
        BrickTypeDef(
            typeId = "disable_physics",
            category = BrickCategory.PHYSICS,
            shape = BrickShape.STACK,
            templateRu = "Выключить физику для {target}",
            templateEn = "Disable physics for {target}",
            params = listOf(
                BrickParamDef("target", "Объект", "Object", BrickParamType.OBJECT, "Себя")
            )
        ),
        BrickTypeDef(
            typeId = "set_gravity",
            category = BrickCategory.PHYSICS,
            shape = BrickShape.STACK,
            templateRu = "Гравитация X: {gx} Y: {gy}",
            templateEn = "Set gravity X: {gx} Y: {gy}",
            params = listOf(
                BrickParamDef("gx", "GX", "GX", BrickParamType.NUMBER, "0"),
                BrickParamDef("gy", "GY", "GY", BrickParamType.NUMBER, "-500")
            )
        ),
        BrickTypeDef(
            typeId = "set_velocity",
            category = BrickCategory.PHYSICS,
            shape = BrickShape.STACK,
            templateRu = "Скорость {target} X: {vx} Y: {vy}",
            templateEn = "Set velocity {target} X: {vx} Y: {vy}",
            params = listOf(
                BrickParamDef("target", "Объект", "Object", BrickParamType.OBJECT, "Себя"),
                BrickParamDef("vx", "VX", "VX", BrickParamType.NUMBER, "0"),
                BrickParamDef("vy", "VY", "VY", BrickParamType.NUMBER, "0")
            )
        ),
        BrickTypeDef(
            typeId = "add_impulse",
            category = BrickCategory.PHYSICS,
            shape = BrickShape.STACK,
            templateRu = "Толкнуть {target} силой X: {fx} Y: {fy}",
            templateEn = "Apply impulse to {target} X: {fx} Y: {fy}",
            params = listOf(
                BrickParamDef("target", "Объект", "Object", BrickParamType.OBJECT, "Себя"),
                BrickParamDef("fx", "FX", "FX", BrickParamType.NUMBER, "0"),
                BrickParamDef("fy", "FY", "FY", BrickParamType.NUMBER, "350")
            )
        ),
        BrickTypeDef(
            typeId = "set_bounce",
            category = BrickCategory.PHYSICS,
            shape = BrickShape.STACK,
            templateRu = "Упругость {target}: {bounce}",
            templateEn = "Set bounce {target}: {bounce}",
            params = listOf(
                BrickParamDef("target", "Объект", "Object", BrickParamType.OBJECT, "Себя"),
                BrickParamDef("bounce", "Упругость (0..1)", "Bounce (0..1)", BrickParamType.NUMBER, "0.4")
            )
        ),
        BrickTypeDef(
            typeId = "set_friction",
            category = BrickCategory.PHYSICS,
            shape = BrickShape.STACK,
            templateRu = "Трение {target}: {friction}",
            templateEn = "Set friction {target}: {friction}",
            params = listOf(
                BrickParamDef("target", "Объект", "Object", BrickParamType.OBJECT, "Себя"),
                BrickParamDef("friction", "Трение (0..1)", "Friction (0..1)", BrickParamType.NUMBER, "0.15")
            )
        ),
        BrickTypeDef(
            typeId = "slide",
            category = BrickCategory.PHYSICS,
            shape = BrickShape.STACK,
            templateRu = "Скользить {target}: трение {friction}",
            templateEn = "Slide {target}: friction {friction}",
            params = listOf(
                BrickParamDef("target", "Объект", "Object", BrickParamType.OBJECT, "Себя"),
                BrickParamDef("friction", "Трение (0 = скольжение)", "Friction (0 = slide)", BrickParamType.NUMBER, "0")
            )
        ),
        BrickTypeDef(
            typeId = "bounce_back",
            category = BrickCategory.PHYSICS,
            shape = BrickShape.STACK,
            templateRu = "Отскакивать {target}: упругость {bounce}",
            templateEn = "Bounce back {target}: bounce {bounce}",
            params = listOf(
                BrickParamDef("target", "Объект", "Object", BrickParamType.OBJECT, "Себя"),
                BrickParamDef("bounce", "Упругость (0..1)", "Bounce (0..1)", BrickParamType.NUMBER, "0.9")
            )
        ),
        BrickTypeDef(
            typeId = "stop_physics",
            category = BrickCategory.PHYSICS,
            shape = BrickShape.STACK,
            templateRu = "Остановить физику {target}",
            templateEn = "Stop physics for {target}",
            params = listOf(
                BrickParamDef("target", "Объект", "Object", BrickParamType.OBJECT, "Себя")
            )
        ),
        // ---------- Свет ----------
        BrickTypeDef(
            typeId = "create_point_light",
            category = BrickCategory.LIGHT,
            shape = BrickShape.STACK,
            sceneMode = BrickSceneMode.ONLY_3D,
            templateRu = "Точечный свет {name} X: {x} Y: {y} Z: {z} цвет {color} сила {intensity} радиус {range}",
            templateEn = "Point light {name} X: {x} Y: {y} Z: {z} color {color} intensity {intensity} range {range}",
            params = listOf(
                BrickParamDef("name", "Имя", "Name", BrickParamType.TEXT, "свет1"),
                BrickParamDef("x", "X", "X", BrickParamType.NUMBER, "0"),
                BrickParamDef("y", "Y", "Y", BrickParamType.NUMBER, "220"),
                BrickParamDef("z", "Z", "Z", BrickParamType.NUMBER, "180"),
                BrickParamDef(
                    key = "color", labelRu = "Цвет", labelEn = "Color", type = BrickParamType.CHOICE, defaultValue = "белый",
                    choicesRu = listOf("белый", "жёлтый", "оранжевый", "красный", "голубой", "синий", "зелёный", "фиолетовый", "розовый", "серый"),
                    choicesEn = listOf("white", "yellow", "orange", "red", "cyan", "blue", "green", "purple", "pink", "gray")
                ),
                BrickParamDef("intensity", "Сила", "Intensity", BrickParamType.NUMBER, "1.5"),
                BrickParamDef("range", "Радиус", "Range", BrickParamType.NUMBER, "600")
            )
        ),
        BrickTypeDef(
            typeId = "create_dir_light",
            category = BrickCategory.LIGHT,
            shape = BrickShape.STACK,
            sceneMode = BrickSceneMode.ONLY_3D,
            templateRu = "Направленный свет {name} X: {x} Y: {y} Z: {z} RX: {rotX}° RY: {rotY}° цвет {color} сила {intensity}",
            templateEn = "Directional light {name} X: {x} Y: {y} Z: {z} RX: {rotX}° RY: {rotY}° color {color} intensity {intensity}",
            params = listOf(
                BrickParamDef("name", "Имя", "Name", BrickParamType.TEXT, "солнце1"),
                BrickParamDef("x", "X", "X", BrickParamType.NUMBER, "0"),
                BrickParamDef("y", "Y", "Y", BrickParamType.NUMBER, "320"),
                BrickParamDef("z", "Z", "Z", BrickParamType.NUMBER, "0"),
                BrickParamDef("rotX", "Наклон X", "Pitch X", BrickParamType.NUMBER, "-45"),
                BrickParamDef("rotY", "Поворот Y", "Yaw Y", BrickParamType.NUMBER, "-30"),
                BrickParamDef(
                    key = "color", labelRu = "Цвет", labelEn = "Color", type = BrickParamType.CHOICE, defaultValue = "белый",
                    choicesRu = listOf("белый", "жёлтый", "оранжевый", "красный", "голубой", "синий", "зелёный", "фиолетовый", "розовый", "серый"),
                    choicesEn = listOf("white", "yellow", "orange", "red", "cyan", "blue", "green", "purple", "pink", "gray")
                ),
                BrickParamDef("intensity", "Сила", "Intensity", BrickParamType.NUMBER, "1.2")
            )
        ),
        BrickTypeDef(
            typeId = "set_ambient_light",
            category = BrickCategory.LIGHT,
            shape = BrickShape.STACK,
            sceneMode = BrickSceneMode.ONLY_3D,
            templateRu = "Общий свет цвет {color} сила {intensity}",
            templateEn = "Ambient light color {color} intensity {intensity}",
            params = listOf(
                BrickParamDef(
                    key = "color", labelRu = "Цвет", labelEn = "Color", type = BrickParamType.CHOICE, defaultValue = "белый",
                    choicesRu = listOf("белый", "жёлтый", "оранжевый", "красный", "голубой", "синий", "зелёный", "фиолетовый", "розовый", "серый"),
                    choicesEn = listOf("white", "yellow", "orange", "red", "cyan", "blue", "green", "purple", "pink", "gray")
                ),
                BrickParamDef("intensity", "Сила", "Intensity", BrickParamType.NUMBER, "0.55")
            )
        ),
        BrickTypeDef(
            typeId = "set_light_pos",
            category = BrickCategory.LIGHT,
            shape = BrickShape.STACK,
            sceneMode = BrickSceneMode.ONLY_3D,
            templateRu = "Позиция света {name} X: {x} Y: {y} Z: {z}",
            templateEn = "Set light {name} pos X: {x} Y: {y} Z: {z}",
            params = listOf(
                BrickParamDef("name", "Имя", "Name", BrickParamType.TEXT, "свет1"),
                BrickParamDef("x", "X", "X", BrickParamType.NUMBER, "0"),
                BrickParamDef("y", "Y", "Y", BrickParamType.NUMBER, "220"),
                BrickParamDef("z", "Z", "Z", BrickParamType.NUMBER, "180")
            )
        ),
        BrickTypeDef(
            typeId = "set_light_color",
            category = BrickCategory.LIGHT,
            shape = BrickShape.STACK,
            sceneMode = BrickSceneMode.ONLY_3D,
            templateRu = "Цвет света {name}: {color}",
            templateEn = "Light {name} color: {color}",
            params = listOf(
                BrickParamDef("name", "Имя", "Name", BrickParamType.TEXT, "свет1"),
                BrickParamDef(
                    key = "color", labelRu = "Цвет", labelEn = "Color", type = BrickParamType.CHOICE, defaultValue = "жёлтый",
                    choicesRu = listOf("белый", "жёлтый", "оранжевый", "красный", "голубой", "синий", "зелёный", "фиолетовый", "розовый", "серый"),
                    choicesEn = listOf("white", "yellow", "orange", "red", "cyan", "blue", "green", "purple", "pink", "gray")
                )
            )
        ),
        BrickTypeDef(
            typeId = "set_light_intensity",
            category = BrickCategory.LIGHT,
            shape = BrickShape.STACK,
            sceneMode = BrickSceneMode.ONLY_3D,
            templateRu = "Яркость света {name}: {intensity} радиус {range}",
            templateEn = "Light {name} intensity: {intensity} range {range}",
            params = listOf(
                BrickParamDef("name", "Имя", "Name", BrickParamType.TEXT, "свет1"),
                BrickParamDef("intensity", "Сила", "Intensity", BrickParamType.NUMBER, "2.0"),
                BrickParamDef("range", "Радиус", "Range", BrickParamType.NUMBER, "600")
            )
        ),
        BrickTypeDef(
            typeId = "toggle_light",
            category = BrickCategory.LIGHT,
            shape = BrickShape.STACK,
            sceneMode = BrickSceneMode.ONLY_3D,
            templateRu = "Свет {name}: {mode}",
            templateEn = "Light {name}: {mode}",
            params = listOf(
                BrickParamDef("name", "Имя", "Name", BrickParamType.TEXT, "свет1"),
                BrickParamDef(
                    "mode", "Режим", "Mode", BrickParamType.CHOICE, "включить",
                    choicesRu = listOf("включить", "выключить"),
                    choicesEn = listOf("on", "off")
                )
            )
        )
    )

    private val byIdMap: Map<String, BrickTypeDef> = all.associateBy { it.typeId }

    private fun targetParam(key: String = "target", defaultVal: String = "Объект 1") =
        BrickParamDef(key, "Объект", "Object", BrickParamType.OBJECT, defaultVal)

    private val globalOverrides: Map<String, BrickTypeDef> by lazy {
        fun withTarget(
            id: String,
            ru: String,
            en: String,
            key: String = "target",
            defaultVal: String = "Объект 1",
            prepend: Boolean = true
        ): Pair<String, BrickTypeDef>? {
            val base = byIdMap[id] ?: return null
            val existing = base.params.filterNot { it.key == key }
            val newParams = if (prepend) listOf(targetParam(key, defaultVal)) + existing else existing + targetParam(key, defaultVal)
            return id to base.copy(templateRu = ru, templateEn = en, params = newParams)
        }

        fun replaceDefaultTarget(id: String): Pair<String, BrickTypeDef>? {
            val base = byIdMap[id] ?: return null
            val newParams = base.params.map { p ->
                if (p.key == "target") p.copy(defaultValue = "Объект 1") else p
            }
            return id to base.copy(params = newParams)
        }

        listOfNotNull(
            // События
            withTarget("when_tapped", "При нажатии на «{target}»", "When «{target}» is tapped"),
            withTarget("when_released", "При отпускании от «{target}»", "When released from «{target}»"),
            run {
                val base = byIdMap["when_collides"] ?: return@run null
                val targetP = BrickParamDef("target", "С кем", "With object", BrickParamType.OBJECT, "Объект 2")
                "when_collides" to base.copy(
                    templateRu = "При столкновении «{selfTarget}» с «{target}»",
                    templateEn = "When «{selfTarget}» collides with «{target}»",
                    params = listOf(targetParam("selfTarget", "Объект 1"), targetP)
                )
            },
            // 2D движение
            withTarget("place_at", "Поместить {target} в X: {x} Y: {y}", "Place {target} at X: {x} Y: {y}"),
            withTarget("set_x", "Задать X для {target}: {x}", "Set X of {target} to {x}"),
            withTarget("set_y", "Задать Y для {target}: {y}", "Set Y of {target} to {y}"),
            withTarget("change_x", "Изменить X у {target} на {dx}", "Change X of {target} by {dx}"),
            withTarget("change_y", "Изменить Y у {target} на {dy}", "Change Y of {target} by {dy}"),
            withTarget("move_steps", "Идти {target} {steps} шагов", "Move {target} {steps} steps"),
            withTarget("turn_right", "Повернуть {target} вправо на {deg}°", "Turn {target} right {deg}°"),
            withTarget("turn_left", "Повернуть {target} влево на {deg}°", "Turn {target} left {deg}°"),
            withTarget("point_direction", "Направление {target}: {deg}°", "Point {target} in direction {deg}°"),
            withTarget("glide", "Плыть {target} {sec} сек. в X: {x} Y: {y}", "Glide {target} {sec} sec to X: {x} Y: {y}"),
            withTarget("bounce_edge", "Оттолкнуться от края: {target}", "Bounce off edge: {target}"),
            // Внешность / Образы
            withTarget("show", "Показать {target}", "Show {target}"),
            withTarget("hide", "Скрыть {target}", "Hide {target}"),
            withTarget("set_size", "Размер {target}: {size}%", "Set size of {target} to {size}%"),
            withTarget("change_size", "Изменить размер {target} на {delta}%", "Change size of {target} by {delta}%"),
            withTarget("set_transparency", "Прозрачность {target}: {alpha}%", "Set transparency of {target} to {alpha}%"),
            withTarget("change_transparency", "Изменить прозрачность {target} на {delta}%", "Change transparency of {target} by {delta}%"),
            withTarget("set_brightness", "Яркость {target}: {brightness}%", "Set brightness of {target} to {brightness}%"),
            withTarget("change_brightness", "Изменить яркость {target} на {delta}%", "Change brightness of {target} by {delta}%"),
            withTarget("say_text", "{target} говорит: {text}", "{target} says: {text}"),
            withTarget("set_look", "Образ для {target}: {look}", "Set look of {target} to {look}"),
            withTarget("next_look", "Следующий образ у {target}", "Next look of {target}"),
            // 3D перемещение / поворот / масштаб
            withTarget("glide_3d", "Плыть {target} {sec} сек. в X: {x} Y: {y} Z: {z}", "Glide {target} {sec} sec to X: {x} Y: {y} Z: {z}"),
            withTarget("set_pos_3d", "Позиция {target} X: {x} Y: {y} Z: {z}", "Position {target} X: {x} Y: {y} Z: {z}"),
            withTarget("change_pos_3d", "Сдвинуть {target} X: {dx} Y: {dy} Z: {dz}", "Move {target} X: {dx} Y: {dy} Z: {dz}"),
            withTarget("rotate_3d", "Повернуть {target} на X: {rx}° Y: {ry}° Z: {rz}°", "Rotate {target} X: {rx}° Y: {ry}° Z: {rz}°"),
            withTarget("set_rotation_3d", "Угол {target} X: {rx}° Y: {ry}° Z: {rz}°", "Set rotation of {target} X: {rx}° Y: {ry}° Z: {rz}°"),
            withTarget("rotate_x", "Повернуть {target} по X на {deg}°", "Rotate {target} X by {deg}°"),
            withTarget("rotate_y", "Повернуть {target} по Y на {deg}°", "Rotate {target} Y by {deg}°"),
            withTarget("rotate_z", "Повернуть {target} по Z на {deg}°", "Rotate {target} Z by {deg}°"),
            withTarget("look_at_object", "Повернуть «{selfTarget}» к «{target}»", "Point «{selfTarget}» at «{target}»", key = "selfTarget", defaultVal = "Объект 1"),
            withTarget("set_scale_xyz", "Пропорции {target} X: {sx}% Y: {sy}% Z: {sz}%", "Scale {target} X: {sx}% Y: {sy}% Z: {sz}%"),
            withTarget("change_scale_xyz", "Изменить размер {target} на X: {dx}% Y: {dy}% Z: {dz}%", "Change size of {target} by X: {dx}% Y: {dy}% Z: {dz}%"),
            // Джойстик
            withTarget("move_with_joystick", "Двигать {target} джойстиком {name} скорость {speed}", "Move {target} with joystick {name} speed {speed}"),
            // Физика (убираем дефолт «Себя» в глобальных скриптах)
            replaceDefaultTarget("enable_physics"),
            replaceDefaultTarget("disable_physics"),
            replaceDefaultTarget("set_velocity"),
            replaceDefaultTarget("add_impulse"),
            replaceDefaultTarget("set_bounce"),
            replaceDefaultTarget("set_friction"),
            replaceDefaultTarget("slide"),
            replaceDefaultTarget("bounce_back"),
            replaceDefaultTarget("stop_physics")
        ).toMap()
    }

    fun byId(typeId: String): BrickTypeDef? = byIdMap[typeId]

    fun effectiveDef(typeId: String, isGlobal: Boolean): BrickTypeDef? =
        if (isGlobal) globalOverrides[typeId] ?: byIdMap[typeId] else byIdMap[typeId]

    fun byCategory(category: BrickCategory, is3d: Boolean = false, isGlobal: Boolean = false): List<BrickTypeDef> {
        val base = when {
            category == BrickCategory.MOTION && is3d ->
                all.filter { it.subcategory == BrickSubcategory.TRANSFORM }
            category == BrickCategory.MOTION && !is3d ->
                all.filter { it.category == BrickCategory.MOTION && it.sceneMode != BrickSceneMode.ONLY_3D }
            else ->
                all.filter { it.category == category }
        }.filter { it.shape != BrickShape.CAP_END && it.shape != BrickShape.MID_BRANCH }
        return if (!isGlobal) {
            base
        } else {
            // В глобальных скриптах убираем дубликаты when_object_tapped и when_object_released, т.к. when_tapped и when_released уже имеют выбор объекта
            base.filterNot { it.typeId == "when_object_tapped" || it.typeId == "when_object_released" }
                .map { globalOverrides[it.typeId] ?: it }
        }
    }

    fun isStructural(typeId: String): Boolean {
        val shape = byIdMap[typeId]?.shape ?: return false
        return shape == BrickShape.CAP_END || shape == BrickShape.MID_BRANCH
    }

    fun findMatchingEndIndex(blocks: List<ScriptBlock>, startIndex: Int): Int? {
        if (startIndex !in blocks.indices) return null
        if (byIdMap[blocks[startIndex].typeId]?.shape != BrickShape.CAP_START) return null
        var depth = 0
        for (i in (startIndex + 1)..blocks.lastIndex) {
            val shape = byIdMap[blocks[i].typeId]?.shape ?: continue
            when (shape) {
                BrickShape.CAP_START -> depth++
                BrickShape.CAP_END -> {
                    if (depth == 0) return i
                    depth--
                }
                else -> Unit
            }
        }
        return null
    }

    fun findMatchingElseIndex(blocks: List<ScriptBlock>, ifIndex: Int): Int? {
        if (ifIndex !in blocks.indices) return null
        if (blocks[ifIndex].typeId != "if_cond") return null
        var depth = 0
        for (i in (ifIndex + 1)..blocks.lastIndex) {
            val def = byIdMap[blocks[i].typeId] ?: continue
            when {
                def.shape == BrickShape.CAP_START -> depth++
                def.shape == BrickShape.CAP_END -> {
                    if (depth == 0) return null
                    depth--
                }
                def.typeId == "else_branch" && depth == 0 -> return i
            }
        }
        return null
    }

    fun branchRange(blocks: List<ScriptBlock>, startIndex: Int): IntRange {
        if (startIndex !in blocks.indices) return startIndex..startIndex
        val def = byIdMap[blocks[startIndex].typeId] ?: return startIndex..startIndex
        return when (def.shape) {
            BrickShape.HAT -> {
                var end = blocks.lastIndex
                for (i in (startIndex + 1)..blocks.lastIndex) {
                    if (byIdMap[blocks[i].typeId]?.shape == BrickShape.HAT) {
                        end = i - 1
                        break
                    }
                }
                startIndex..end
            }
            BrickShape.CAP_START -> {
                val matched = findMatchingEndIndex(blocks, startIndex)
                if (matched != null) {
                    startIndex..matched
                } else {
                    var end = blocks.lastIndex
                    for (i in (startIndex + 1)..blocks.lastIndex) {
                        if (byIdMap[blocks[i].typeId]?.shape == BrickShape.HAT) {
                            end = i - 1
                            break
                        }
                    }
                    startIndex..end
                }
            }
            else -> startIndex..startIndex
        }
    }

    fun removedCountFor(blocks: List<ScriptBlock>, targetId: String): Int {
        val index = blocks.indexOfFirst { it.id == targetId }
        if (index < 0) return 0
        if (isStructural(blocks[index].typeId)) return 0
        val range = branchRange(blocks, index)
        return (range.last - range.first + 1).coerceAtLeast(1)
    }

    fun removeWithStructure(blocks: List<ScriptBlock>, targetId: String): List<ScriptBlock> {
        val index = blocks.indexOfFirst { it.id == targetId }
        if (index < 0) return blocks
        val target = blocks[index]
        if (isStructural(target.typeId)) return blocks
        val def = byIdMap[target.typeId] ?: return blocks.filterNot { it.id == targetId }
        if (def.shape != BrickShape.CAP_START && def.shape != BrickShape.HAT) {
            return blocks.filterNot { it.id == targetId }
        }
        val range = branchRange(blocks, index)
        return blocks.filterIndexed { i, _ -> i !in range }
    }

    fun duplicateWithStructure(blocks: List<ScriptBlock>, index: Int): List<ScriptBlock> {
        if (index !in blocks.indices) return blocks
        val cur = blocks[index]
        if (isStructural(cur.typeId)) return blocks
        val def = byIdMap[cur.typeId]
        val updated = blocks.toMutableList()
        if (def?.shape == BrickShape.CAP_START || def?.shape == BrickShape.HAT) {
            val range = branchRange(blocks, index)
            val copies = blocks.subList(range.first, range.last + 1).map {
                it.copy(id = UUID.randomUUID().toString())
            }
            updated.addAll(range.last + 1, copies)
            return updated
        }
        updated.add(index + 1, cur.copy(id = UUID.randomUUID().toString()))
        return updated
    }

    fun countByCategory(category: BrickCategory, is3d: Boolean = false, isGlobal: Boolean = false): Int =
        byCategory(category, is3d, isGlobal).size

    /** Вычисляет вложенность (отступ) и границы стеков событий для Pocket Code-вида. */
    fun computeLayout(blocks: List<ScriptBlock>, isGlobal: Boolean = false): List<LayoutScriptBlock> {
        val result = ArrayList<LayoutScriptBlock>(blocks.size)
        var currentIndent = 0
        for (i in blocks.indices) {
            val block = blocks[i]
            val def = effectiveDef(block.typeId, isGlobal) ?: continue
            val isHat = def.shape == BrickShape.HAT
            if (isHat) {
                currentIndent = 0
            }
            val displayIndent = when (def.shape) {
                BrickShape.MID_BRANCH, BrickShape.CAP_END -> (currentIndent - 1).coerceAtLeast(0)
                else -> currentIndent
            }
            val nextShape = blocks.getOrNull(i + 1)?.let { effectiveDef(it.typeId, isGlobal)?.shape }
            val isStackStart = i == 0 || isHat
            val isStackEnd = i == blocks.lastIndex || nextShape == BrickShape.HAT

            result.add(
                LayoutScriptBlock(
                    block = block,
                    index = i,
                    def = def,
                    indentLevel = displayIndent,
                    isStackStart = isStackStart,
                    isStackEnd = isStackEnd
                )
            )

            when (def.shape) {
                BrickShape.CAP_START -> currentIndent = (currentIndent + 1).coerceAtMost(5)
                BrickShape.CAP_END -> currentIndent = (currentIndent - 1).coerceAtLeast(0)
                else -> Unit
            }
        }
        return result
    }
}
