package com.most.youblock.game

import com.badlogic.gdx.files.FileHandle
import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.GL20
import com.badlogic.gdx.graphics.Mesh
import com.badlogic.gdx.graphics.Pixmap
import com.badlogic.gdx.graphics.Texture
import com.badlogic.gdx.graphics.VertexAttribute
import com.badlogic.gdx.graphics.VertexAttributes
import com.badlogic.gdx.graphics.g3d.Material
import com.badlogic.gdx.graphics.g3d.Model
import com.badlogic.gdx.graphics.g3d.attributes.BlendingAttribute
import com.badlogic.gdx.graphics.g3d.attributes.ColorAttribute
import com.badlogic.gdx.graphics.g3d.attributes.FloatAttribute
import com.badlogic.gdx.graphics.g3d.attributes.IntAttribute
import com.badlogic.gdx.graphics.g3d.attributes.TextureAttribute
import com.badlogic.gdx.graphics.g3d.utils.ModelBuilder
import kotlin.math.sqrt

/**
 * Разобранный материал из .mtl файла.
 */
data class ParsedMtl(
    val name: String,
    var diffuse: Color = Color(0.88f, 0.88f, 0.88f, 1f),
    var specular: Color? = null,
    var shininess: Float = 0f,
    var alpha: Float = 1f,
    var textureFile: FileHandle? = null,
    var hasExplicitDiffuseColor: Boolean = false
)

/**
 * Один готовый кусок меша (не более MAX_VERTICES_PER_PART вершин — без переполнения short-индексов).
 */
class ParsedMeshPart(
    val id: String,
    val vertices: FloatArray,
    val vertexCount: Int,
    val materialName: String,
    val hasUvs: Boolean
)

/**
 * Результат фонового разбора OBJ + MTL (без вызовов OpenGL).
 */
class ParsedObjModel(
    val parts: List<ParsedMeshPart>,
    val materials: Map<String, ParsedMtl>,
    val minX: Float,
    val minY: Float,
    val minZ: Float,
    val maxX: Float,
    val maxY: Float,
    val maxZ: Float,
    val explicitTexture: FileHandle?,
    val fallbackTexture: FileHandle?
)

/**
 * Декодированный Pixmap + флаг наличия прозрачности (готовится в фоновом потоке).
 */
class PreparedPixmap(
    val pixmap: Pixmap,
    val hasAlpha: Boolean,
    val hasSemiTransparency: Boolean = false
)

/**
 * Быстрый загрузчик OBJ + MTL с поддержкой:
 * - мульти-материалов и отдельных текстур на каждый материал
 * - авто-поиска .mtl и картинок без учёта регистра и Windows-путей
 * - переворота V-координат (flipV) для корректного отображения UV в libGDX
 * - автоматического разбиения больших моделей (>30000 вершин)
 * - корректного отображения альфа-вырезов и двусторонних граней
 */
object ObjModelLoader {
    private const val MAX_VERTICES_PER_PART = 30000 // кратно 3 и строго < Short.MAX_VALUE (32767)
    private const val FLOATS_PER_VERTEX = 8 // x, y, z, nx, ny, nz, u, v
    const val MAX_TEXTURE_SIDE = 1024

    private val IMAGE_EXTENSIONS = setOf("png", "jpg", "jpeg", "bmp")

    private class FloatBuf(initialCapacity: Int = 1024) {
        var data = FloatArray(initialCapacity)
        var size = 0

        fun add(v: Float) {
            if (size == data.size) data = data.copyOf(data.size * 2)
            data[size++] = v
        }

        fun add3(a: Float, b: Float, c: Float) {
            if (size + 3 > data.size) data = data.copyOf(maxOf(data.size * 2, size + 3))
            data[size++] = a
            data[size++] = b
            data[size++] = c
        }

        fun addVertex(
            px: Float, py: Float, pz: Float,
            nx: Float, ny: Float, nz: Float,
            u: Float, v: Float
        ) {
            if (size + FLOATS_PER_VERTEX > data.size) {
                data = data.copyOf(maxOf(data.size * 2, size + FLOATS_PER_VERTEX))
            }
            data[size++] = px
            data[size++] = py
            data[size++] = pz
            data[size++] = nx
            data[size++] = ny
            data[size++] = nz
            data[size++] = u
            data[size++] = v
        }

        fun toArray(): FloatArray = data.copyOf(size)
    }

    private class PartAccumulator(val materialName: String) {
        val verts = FloatBuf(2048)
        var vertexCount = 0
        var hasUvs = false
    }

    /**
     * Разбирает .obj и связанные .mtl на CPU (можно безопасно вызывать из фонового потока).
     */
    fun parse(
        objFile: FileHandle,
        modelDir: FileHandle?,
        explicitTexture: FileHandle?
    ): ParsedObjModel {
        val dir = modelDir ?: objFile.parent()
        val dirFiles = listFilesSafe(dir)

        val positions = FloatBuf(2048)
        val normals = FloatBuf(2048)
        val uvs = FloatBuf(2048)

        val mtlLibNames = LinkedHashSet<String>()
        val finishedParts = ArrayList<ParsedMeshPart>()
        val activeByMtl = LinkedHashMap<String, PartAccumulator>()
        var currentMtl = "default"
        var partCounter = 0

        var minX = Float.POSITIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY
        var minZ = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY
        var maxZ = Float.NEGATIVE_INFINITY

        val tokens = ArrayList<String>(16)

        fun flushPart(acc: PartAccumulator) {
            if (acc.vertexCount <= 0) return
            finishedParts.add(
                ParsedMeshPart(
                    id = "part_${partCounter++}",
                    vertices = acc.verts.toArray(),
                    vertexCount = acc.vertexCount,
                    materialName = acc.materialName,
                    hasUvs = acc.hasUvs
                )
            )
        }

        fun currentAcc(): PartAccumulator {
            val acc = activeByMtl.getOrPut(currentMtl) { PartAccumulator(currentMtl) }
            if (acc.vertexCount + 3 > MAX_VERTICES_PER_PART) {
                flushPart(acc)
                val next = PartAccumulator(currentMtl)
                activeByMtl[currentMtl] = next
                return next
            }
            return acc
        }

        objFile.reader(8192).buffered().use { reader ->
            while (true) {
                val raw = reader.readLine() ?: break
                val line = raw.trim()
                if (line.isEmpty() || line[0] == '#') continue

                splitWhitespace(line, tokens)
                if (tokens.isEmpty()) continue

                when (tokens[0]) {
                    "v" -> if (tokens.size >= 4) {
                        val x = tokens[1].toFloatOrNull() ?: continue
                        val y = tokens[2].toFloatOrNull() ?: continue
                        val z = tokens[3].toFloatOrNull() ?: continue
                        positions.add3(x, y, z)
                        if (x < minX) minX = x
                        if (y < minY) minY = y
                        if (z < minZ) minZ = z
                        if (x > maxX) maxX = x
                        if (y > maxY) maxY = y
                        if (z > maxZ) maxZ = z
                    }

                    "vn" -> if (tokens.size >= 4) {
                        val nx = tokens[1].toFloatOrNull() ?: 0f
                        val ny = tokens[2].toFloatOrNull() ?: 0f
                        val nz = tokens[3].toFloatOrNull() ?: 1f
                        normals.add3(nx, ny, nz)
                    }

                    "vt" -> if (tokens.size >= 3) {
                        val u = tokens[1].toFloatOrNull() ?: 0f
                        val v = tokens[2].toFloatOrNull() ?: 0f
                        uvs.add(u)
                        uvs.add(v)
                    }

                    "mtllib" -> {
                        val rest = line.substring(6).trim()
                        if (rest.isNotEmpty()) mtlLibNames.add(rest)
                    }

                    "usemtl" -> {
                        val rest = line.substring(6).trim()
                        currentMtl = rest.ifEmpty { "default" }
                    }

                    "f" -> {
                        val refCount = tokens.size - 1
                        if (refCount < 3) continue
                        val posCount = positions.size / 3
                        val uvCount = uvs.size / 2
                        val norCount = normals.size / 3

                        val pIdx = IntArray(refCount)
                        val tIdx = IntArray(refCount)
                        val nIdx = IntArray(refCount)
                        var valid = 0

                        for (i in 1..refCount) {
                            val tok = tokens[i]
                            val s1 = tok.indexOf('/')
                            val pStr: String
                            val tStr: String?
                            val nStr: String?
                            if (s1 < 0) {
                                pStr = tok
                                tStr = null
                                nStr = null
                            } else {
                                pStr = tok.substring(0, s1)
                                val s2 = tok.indexOf('/', s1 + 1)
                                if (s2 < 0) {
                                    tStr = tok.substring(s1 + 1)
                                    nStr = null
                                } else {
                                    tStr = tok.substring(s1 + 1, s2)
                                    nStr = tok.substring(s2 + 1)
                                }
                            }
                            val p = resolveIndex(pStr, posCount)
                            if (p < 0) continue
                            pIdx[valid] = p
                            tIdx[valid] = if (tStr.isNullOrEmpty()) -1 else resolveIndex(tStr, uvCount)
                            nIdx[valid] = if (nStr.isNullOrEmpty()) -1 else resolveIndex(nStr, norCount)
                            valid++
                        }

                        if (valid < 3) continue

                        // Веерная триангуляция полигона (треугольники, квады, n-угольники)
                        for (k in 1 until valid - 1) {
                            val acc = currentAcc()
                            val i0 = 0
                            val i1 = k
                            val i2 = k + 1

                            val p0 = pIdx[i0] * 3
                            val p1 = pIdx[i1] * 3
                            val p2 = pIdx[i2] * 3

                            val ax = positions.data[p0]
                            val ay = positions.data[p0 + 1]
                            val az = positions.data[p0 + 2]
                            val bx = positions.data[p1]
                            val by = positions.data[p1 + 1]
                            val bz = positions.data[p1 + 2]
                            val cx = positions.data[p2]
                            val cy = positions.data[p2 + 1]
                            val cz = positions.data[p2 + 2]

                            // Нормаль грани как запасной вариант, если у вершины нет vn
                            val ux = bx - ax
                            val uy = by - ay
                            val uz = bz - az
                            val vx = cx - ax
                            val vy = cy - ay
                            val vz = cz - az
                            var fnx = uy * vz - uz * vy
                            var fny = uz * vx - ux * vz
                            var fnz = ux * vy - uy * vx
                            val flen = sqrt(fnx * fnx + fny * fny + fnz * fnz)
                            if (flen > 1e-6f) {
                                fnx /= flen
                                fny /= flen
                                fnz /= flen
                            } else {
                                fnx = 0f; fny = 0f; fnz = 1f
                            }

                            emitVertex(acc, ax, ay, az, nIdx[i0], normals, fnx, fny, fnz, tIdx[i0], uvs)
                            emitVertex(acc, bx, by, bz, nIdx[i1], normals, fnx, fny, fnz, tIdx[i1], uvs)
                            emitVertex(acc, cx, cy, cz, nIdx[i2], normals, fnx, fny, fnz, tIdx[i2], uvs)
                            acc.vertexCount += 3
                        }
                    }
                }
            }
        }

        for (acc in activeByMtl.values) flushPart(acc)

        if (finishedParts.isEmpty()) {
            throw IllegalStateException("OBJ содержит 0 граней")
        }

        // Парсим все указанные .mtl файлы; если mtllib не указан, ищем любой .mtl рядом с .obj
        val materials = HashMap<String, ParsedMtl>()
        var loadedAnyMtl = false
        for (libName in mtlLibNames) {
            val mtlFile = resolveFile(dirFiles, libName, matchStem = false)
            if (mtlFile != null) {
                parseMtl(mtlFile, dirFiles, materials)
                loadedAnyMtl = true
            }
        }
        if (!loadedAnyMtl) {
            dirFiles.firstOrNull { it.name().endsWith(".mtl", ignoreCase = true) }?.let {
                parseMtl(it, dirFiles, materials)
            }
        }

        // Запасная текстура: если явная текстура не выбрана и .mtl не дал ни одной текстуры,
        // автоматически берём картинку из папки модели (например, skin.png / diffuse.jpg).
        val anyMtlTexture = materials.values.any { it.textureFile != null }
        val fallbackTexture = if (explicitTexture == null && !anyMtlTexture) {
            findFallbackImage(dirFiles)
        } else {
            null
        }

        // Если в OBJ были координаты только в неиспользуемых вершинах, пересчитываем границы безопасно
        if (!minX.isFinite() || !maxX.isFinite()) {
            minX = -1f; minY = -1f; minZ = -1f
            maxX = 1f; maxY = 1f; maxZ = 1f
        }

        return ParsedObjModel(
            parts = finishedParts,
            materials = materials,
            minX = minX, minY = minY, minZ = minZ,
            maxX = maxX, maxY = maxY, maxZ = maxZ,
            explicitTexture = explicitTexture,
            fallbackTexture = fallbackTexture
        )
    }

    /**
     * Загружает и при необходимости уменьшает Pixmap в фоновом потоке.
     */
    fun decodePixmap(file: FileHandle, maxSide: Int = MAX_TEXTURE_SIDE): PreparedPixmap? {
        return try {
            val src = Pixmap(file)
            val side = maxOf(src.width, src.height)
            val pixmap = if (side <= maxSide) src else scaleDown(src, side, maxSide)
            val alphaInfo = detectTransparency(pixmap)
            PreparedPixmap(pixmap, alphaInfo.first, alphaInfo.second)
        } catch (e: Exception) {
            null
        }
    }

    /**
     * Собирает готовый libGDX Model на GL-потоке из предварительно разобранных данных и текстур.
     */
    fun buildModel(
        parsed: ParsedObjModel,
        textureProvider: (FileHandle) -> Pair<Texture, Boolean>?
    ): Model {
        val attrs = VertexAttributes(
            VertexAttribute.Position(),
            VertexAttribute.Normal(),
            VertexAttribute.TexCoords(0)
        )

        val mb = ModelBuilder()
        mb.begin()

        val resolvedMaterials = HashMap<String, Material>()
        fun materialFor(name: String): Material {
            return resolvedMaterials.getOrPut(name) {
                val parsedMtl = parsed.materials[name]
                val mat = Material(name)
                // Отключаем отсечение задних граней — импортированные OBJ часто имеют инвертированные нормали
                mat.set(IntAttribute.createCullFace(GL20.GL_NONE))

                val texFile = parsed.explicitTexture ?: parsedMtl?.textureFile ?: parsed.fallbackTexture
                val texPair = texFile?.let { textureProvider(it) }
                val alpha = parsedMtl?.alpha ?: 1f

                if (texPair != null) {
                    val (tex, hasAlpha) = texPair
                    mat.set(TextureAttribute.createDiffuse(tex))
                    // Если текстура задана пользователем или в .mtl был чёрный Kd,
                    // выставляем белый множитель цвета, чтобы текстура не становилась чёрной
                    val mtlDiffuse = parsedMtl?.diffuse
                    val isNearBlack = mtlDiffuse != null &&
                        (mtlDiffuse.r + mtlDiffuse.g + mtlDiffuse.b) < 0.08f
                    val finalColor = when {
                        parsed.explicitTexture != null -> Color.WHITE
                        mtlDiffuse == null || !parsedMtl.hasExplicitDiffuseColor || isNearBlack -> Color.WHITE
                        else -> mtlDiffuse
                    }
                    mat.set(ColorAttribute.createDiffuse(finalColor))

                    if (alpha < 0.99f) {
                        mat.set(BlendingAttribute(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA, alpha))
                        if (hasAlpha) mat.set(FloatAttribute.createAlphaTest(0.05f))
                    } else if (hasAlpha) {
                        // Вырез по альфе (листва/сетка): сохраняем запись в буфер глубины без артефактов сортировки
                        mat.set(FloatAttribute.createAlphaTest(0.45f))
                    }
                } else {
                    val diffuse = parsedMtl?.diffuse ?: Color(0.88f, 0.88f, 0.88f, 1f)
                    mat.set(ColorAttribute.createDiffuse(diffuse))
                    if (alpha < 0.99f) {
                        mat.set(BlendingAttribute(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA, alpha))
                    }
                }

                parsedMtl?.specular?.let { spec ->
                    mat.set(ColorAttribute.createSpecular(spec))
                    if (parsedMtl.shininess > 0f) {
                        mat.set(FloatAttribute.createShininess(parsedMtl.shininess.coerceIn(1f, 128f)))
                    }
                }
                mat
            }
        }

        for (part in parsed.parts) {
            val mesh = Mesh(true, part.vertexCount, part.vertexCount, attrs)
            mesh.setVertices(part.vertices, 0, part.vertexCount * FLOATS_PER_VERTEX)
            val indices = ShortArray(part.vertexCount) { it.toShort() }
            mesh.setIndices(indices)
            mb.part(part.id, mesh, GL20.GL_TRIANGLES, materialFor(part.materialName))
        }

        return mb.end()
    }

    private fun emitVertex(
        acc: PartAccumulator,
        px: Float, py: Float, pz: Float,
        nIndex: Int, normals: FloatBuf,
        fnx: Float, fny: Float, fnz: Float,
        tIndex: Int, uvs: FloatBuf
    ) {
        var nx = fnx
        var ny = fny
        var nz = fnz
        if (nIndex >= 0) {
            val ni = nIndex * 3
            val rawX = normals.data[ni]
            val rawY = normals.data[ni + 1]
            val rawZ = normals.data[ni + 2]
            val len = sqrt(rawX * rawX + rawY * rawY + rawZ * rawZ)
            if (len > 1e-6f) {
                nx = rawX / len
                ny = rawY / len
                nz = rawZ / len
            }
        }

        var u = 0f
        var v = 0f
        if (tIndex >= 0) {
            val ti = tIndex * 2
            u = uvs.data[ti]
            // В OBJ V растёт снизу вверх, в libGDX — сверху вниз
            v = 1f - uvs.data[ti + 1]
            acc.hasUvs = true
        }

        acc.verts.addVertex(px, py, pz, nx, ny, nz, u, v)
    }

    private fun parseMtl(
        mtlFile: FileHandle,
        dirFiles: List<FileHandle>,
        out: MutableMap<String, ParsedMtl>
    ) {
        val tokens = ArrayList<String>(8)
        var current: ParsedMtl? = null

        try {
            mtlFile.reader(4096).buffered().use { reader ->
                while (true) {
                    val raw = reader.readLine() ?: break
                    val line = raw.trim()
                    if (line.isEmpty() || line[0] == '#') continue
                    splitWhitespace(line, tokens)
                    if (tokens.isEmpty()) continue

                    when (tokens[0].lowercase()) {
                        "newmtl" -> {
                            val name = line.substring(6).trim().ifEmpty { "default" }
                            current = out.getOrPut(name) { ParsedMtl(name) }
                        }

                        "kd" -> if (current != null && tokens.size >= 4) {
                            val r = (tokens[1].toFloatOrNull() ?: 1f).coerceIn(0f, 1f)
                            val g = (tokens[2].toFloatOrNull() ?: 1f).coerceIn(0f, 1f)
                            val b = (tokens[3].toFloatOrNull() ?: 1f).coerceIn(0f, 1f)
                            current!!.diffuse = Color(r, g, b, 1f)
                            current!!.hasExplicitDiffuseColor = true
                        }

                        "ks" -> if (current != null && tokens.size >= 4) {
                            val r = (tokens[1].toFloatOrNull() ?: 0f).coerceIn(0f, 1f)
                            val g = (tokens[2].toFloatOrNull() ?: 0f).coerceIn(0f, 1f)
                            val b = (tokens[3].toFloatOrNull() ?: 0f).coerceIn(0f, 1f)
                            if (r + g + b > 0.01f) {
                                current!!.specular = Color(r, g, b, 1f)
                            }
                        }

                        "ns" -> if (current != null && tokens.size >= 2) {
                            current!!.shininess = tokens[1].toFloatOrNull() ?: 0f
                        }

                        "d" -> if (current != null && tokens.size >= 2) {
                            current!!.alpha = (tokens[1].toFloatOrNull() ?: 1f).coerceIn(0f, 1f)
                        }

                        "tr" -> if (current != null && tokens.size >= 2) {
                            current!!.alpha = (1f - (tokens[1].toFloatOrNull() ?: 0f)).coerceIn(0f, 1f)
                        }

                        "map_kd" -> if (current != null) {
                            val texRef = extractMtlTexturePath(tokens)
                            if (texRef != null) {
                                resolveFile(dirFiles, texRef, matchStem = true)?.let {
                                    current!!.textureFile = it
                                }
                            }
                        }
                    }
                }
            }
        } catch (_: Exception) {
            // Повреждённый .mtl не должен ломать загрузку самой геометрии
        }
    }

    /** Извлекает путь файла из строки map_Kd, пропуская флаги вида -s 1 1 1, -o 0 0 0, -clamp on и т.п. */
    private fun extractMtlTexturePath(tokens: List<String>): String? {
        var i = 1
        while (i < tokens.size) {
            val t = tokens[i]
            if (t.startsWith("-")) {
                i += when (t.lowercase()) {
                    "-s", "-o", "-t" -> 4
                    "-mm" -> 3
                    "-blendu", "-blendv", "-clamp", "-bm", "-boost", "-texres", "-imfchan", "-cc" -> 2
                    else -> 1
                }
            } else {
                return tokens.subList(i, tokens.size).joinToString(" ").trim()
            }
        }
        return null
    }

    private fun resolveFile(dirFiles: List<FileHandle>, rawPath: String, matchStem: Boolean): FileHandle? {
        val cleaned = rawPath.trim().trim('"').trim('\'')
        if (cleaned.isEmpty()) return null
        val fileName = cleaned.substringAfterLast('\\').substringAfterLast('/')
        if (fileName.isEmpty()) return null

        // 1. Точное совпадение
        dirFiles.firstOrNull { it.name() == fileName }?.let { return it }
        // 2. Без учёта регистра (актуально для моделей из Windows/Blender)
        dirFiles.firstOrNull { it.name().equals(fileName, ignoreCase = true) }?.let { return it }
        // 3. По имени без расширения (если .webp/.bmp перекодировался в .png)
        if (matchStem) {
            val stem = fileName.substringBeforeLast('.')
            dirFiles.firstOrNull {
                val fName = it.name()
                val ext = fName.substringAfterLast('.', "").lowercase()
                ext in IMAGE_EXTENSIONS && fName.substringBeforeLast('.').equals(stem, ignoreCase = true)
            }?.let { return it }
        }
        return null
    }

    private fun findFallbackImage(dirFiles: List<FileHandle>): FileHandle? {
        val images = dirFiles.filter {
            val ext = it.name().substringAfterLast('.', "").lowercase()
            ext in IMAGE_EXTENSIONS
        }
        if (images.isEmpty()) return null
        return images.firstOrNull { it.name().equals("texture.png", ignoreCase = true) }
            ?: images.firstOrNull { it.name().contains("diffuse", ignoreCase = true) }
            ?: images.firstOrNull { it.name().contains("albedo", ignoreCase = true) }
            ?: images.firstOrNull { it.name().contains("color", ignoreCase = true) }
            ?: images.first()
    }

    private fun listFilesSafe(dir: FileHandle?): List<FileHandle> {
        if (dir == null || !dir.isDirectory) return emptyList()
        return try {
            dir.list().filter { !it.isDirectory }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun resolveIndex(token: String, size: Int): Int {
        if (token.isEmpty() || size <= 0) return -1
        val n = token.toIntOrNull() ?: return -1
        val idx = if (n < 0) size + n else n - 1
        return if (idx in 0 until size) idx else -1
    }

    private fun splitWhitespace(line: String, out: MutableList<String>) {
        out.clear()
        val len = line.length
        var i = 0
        while (i < len) {
            while (i < len && line[i] <= ' ') i++
            if (i >= len) break
            val start = i
            while (i < len && line[i] > ' ') i++
            out.add(line.substring(start, i))
        }
    }

    private fun scaleDown(src: Pixmap, side: Int, maxSide: Int): Pixmap {
        val k = maxSide.toFloat() / side
        val w = (src.width * k).toInt().coerceAtLeast(1)
        val h = (src.height * k).toInt().coerceAtLeast(1)
        val dst = Pixmap(w, h, src.format)
        dst.setFilter(Pixmap.Filter.BiLinear)
        dst.drawPixmap(src, 0, 0, src.width, src.height, 0, 0, w, h)
        src.dispose()
        return dst
    }

    /** Быстрая выборочная проверка альфа-канала: (есть ли вырез/прозрачность, есть ли реальная полупрозрачность). */
    private fun detectTransparency(pixmap: Pixmap): Pair<Boolean, Boolean> {
        val fmt = pixmap.format
        if (fmt != Pixmap.Format.RGBA8888 && fmt != Pixmap.Format.RGBA4444 && fmt != Pixmap.Format.LuminanceAlpha) {
            return false to false
        }
        val w = pixmap.width
        val h = pixmap.height
        val stepX = maxOf(1, w / 32)
        val stepY = maxOf(1, h / 32)
        var cutoutCount = 0
        var semiCount = 0
        var y = 0
        while (y < h) {
            var x = 0
            while (x < w) {
                val a = pixmap.getPixel(x, y) and 0xFF
                if (a < 240) {
                    if (a <= 15) cutoutCount++ else semiCount++
                    if (cutoutCount >= 2 && semiCount >= 2) return true to true
                }
                x += stepX
            }
            y += stepY
        }
        val hasSemi = semiCount >= 2
        val hasAlpha = hasSemi || cutoutCount >= 2
        return hasAlpha to hasSemi
    }
}
