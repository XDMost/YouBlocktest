package com.most.youblock.game

import com.badlogic.gdx.graphics.GL20
import com.badlogic.gdx.graphics.VertexAttributes
import com.badlogic.gdx.graphics.g3d.ModelInstance
import com.badlogic.gdx.graphics.g3d.model.Node
import com.badlogic.gdx.math.Matrix4
import com.badlogic.gdx.math.Vector3
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Треугольный коллайдер для статичных 3D-карт и моделей (.obj, .glb, .gltf, .g3db, .g3dj).
 * Использует математику libGDX (Matrix4 / Vector3) и пространственную сетку по XZ.
 * Гарантирует:
 * - точное положение вложенных узлов (ящики, коробки, мелкие детали);
 * - равномерное сохранение всех узлов без обрезания конца модели;
 * - раздельное разрешение пола/потолка и стен без отбрасывания персонажа назад;
 * - подшагивание (sub-stepping), чтобы не пролетать сквозь тонкие стены и коробки.
 */
class StaticMeshCollider(
    private val localTris: FloatArray
) {
    val triangleCount: Int = localTris.size / 9

    private var worldTris: FloatArray = FloatArray(0)
    private val cachedTransform = Matrix4()
    private var transformInitialized = false

    private var minX = 0f
    private var minY = 0f
    private var minZ = 0f
    private var maxX = 0f
    private var maxY = 0f
    private var maxZ = 0f

    private var gridCellsX = 1
    private var gridCellsZ = 1
    private var cellSizeX = 1f
    private var cellSizeZ = 1f
    private var grid: Array<IntArray> = emptyArray()

    private val tmpVec = Vector3()
    private var cachedEdgeTris: FloatArray = FloatArray(0)
    private val reusableStamp = IntArray(4096)
    private var stampGen = 1
    private val overflowStamp = HashSet<Int>()

    data class ContactResult(
        val pushX: Float,
        val pushY: Float,
        val pushZ: Float,
        val nx: Float,
        val ny: Float,
        val nz: Float
    )

    data class MotionResult(
        val x: Float,
        val y: Float,
        val z: Float,
        val vx: Float,
        val vy: Float,
        val vz: Float
    )

    fun syncTransform(transform: Matrix4) {
        if (transformInitialized && transformMatches(transform, cachedTransform)) return
        cachedTransform.set(transform)
        transformInitialized = true
        rebuildWorldData()
    }

    private fun transformMatches(a: Matrix4, b: Matrix4): Boolean {
        val av = a.`val`
        val bv = b.`val`
        for (i in 0 until 16) {
            if (abs(av[i] - bv[i]) > 0.0005f) return false
        }
        return true
    }

    private fun rebuildWorldData() {
        if (triangleCount <= 0) {
            worldTris = FloatArray(0)
            grid = emptyArray()
            cachedEdgeTris = FloatArray(0)
            return
        }
        if (worldTris.size != localTris.size) {
            worldTris = FloatArray(localTris.size)
        }
        var loX = Float.POSITIVE_INFINITY
        var loY = Float.POSITIVE_INFINITY
        var loZ = Float.POSITIVE_INFINITY
        var hiX = Float.NEGATIVE_INFINITY
        var hiY = Float.NEGATIVE_INFINITY
        var hiZ = Float.NEGATIVE_INFINITY

        val m = cachedTransform.`val`
        var i = 0
        while (i < localTris.size) {
            val lx = localTris[i]
            val ly = localTris[i + 1]
            val lz = localTris[i + 2]
            val wx = m[Matrix4.M00] * lx + m[Matrix4.M01] * ly + m[Matrix4.M02] * lz + m[Matrix4.M03]
            val wy = m[Matrix4.M10] * lx + m[Matrix4.M11] * ly + m[Matrix4.M12] * lz + m[Matrix4.M13]
            val wz = m[Matrix4.M20] * lx + m[Matrix4.M21] * ly + m[Matrix4.M22] * lz + m[Matrix4.M23]
            worldTris[i] = wx
            worldTris[i + 1] = wy
            worldTris[i + 2] = wz
            if (wx < loX) loX = wx
            if (wy < loY) loY = wy
            if (wz < loZ) loZ = wz
            if (wx > hiX) hiX = wx
            if (wy > hiY) hiY = wy
            if (wz > hiZ) hiZ = wz
            i += 3
        }
        minX = loX; minY = loY; minZ = loZ
        maxX = hiX; maxY = hiY; maxZ = hiZ

        val spanX = (maxX - minX).coerceAtLeast(1f)
        val spanZ = (maxZ - minZ).coerceAtLeast(1f)
        val targetCells = when {
            triangleCount > 60000 -> 48
            triangleCount > 20000 -> 36
            triangleCount > 4000 -> 24
            triangleCount > 400 -> 14
            else -> 6
        }
        gridCellsX = targetCells
        gridCellsZ = targetCells
        cellSizeX = spanX / gridCellsX
        cellSizeZ = spanZ / gridCellsZ

        val counts = IntArray(gridCellsX * gridCellsZ)
        for (t in 0 until triangleCount) {
            val b = t * 9
            val tMinX = min(worldTris[b], min(worldTris[b + 3], worldTris[b + 6]))
            val tMaxX = max(worldTris[b], max(worldTris[b + 3], worldTris[b + 6]))
            val tMinZ = min(worldTris[b + 2], min(worldTris[b + 5], worldTris[b + 8]))
            val tMaxZ = max(worldTris[b + 2], max(worldTris[b + 5], worldTris[b + 8]))
            val cx0 = cellX(tMinX)
            val cx1 = cellX(tMaxX)
            val cz0 = cellZ(tMinZ)
            val cz1 = cellZ(tMaxZ)
            for (cz in cz0..cz1) {
                val row = cz * gridCellsX
                for (cx in cx0..cx1) {
                    counts[row + cx]++
                }
            }
        }

        val cells = Array(gridCellsX * gridCellsZ) { idx -> IntArray(counts[idx]) }
        val cursors = IntArray(gridCellsX * gridCellsZ)
        for (t in 0 until triangleCount) {
            val b = t * 9
            val tMinX = min(worldTris[b], min(worldTris[b + 3], worldTris[b + 6]))
            val tMaxX = max(worldTris[b], max(worldTris[b + 3], worldTris[b + 6]))
            val tMinZ = min(worldTris[b + 2], min(worldTris[b + 5], worldTris[b + 8]))
            val tMaxZ = max(worldTris[b + 2], max(worldTris[b + 5], worldTris[b + 8]))
            val cx0 = cellX(tMinX)
            val cx1 = cellX(tMaxX)
            val cz0 = cellZ(tMinZ)
            val cz1 = cellZ(tMaxZ)
            for (cz in cz0..cz1) {
                val row = cz * gridCellsX
                for (cx in cx0..cx1) {
                    val idx = row + cx
                    cells[idx][cursors[idx]++] = t
                }
            }
        }
        grid = cells

        // Равномерно прореженная выборка треугольников для отображения синего хитбокса
        val maxDebugTris = 4500
        if (triangleCount <= maxDebugTris) {
            cachedEdgeTris = worldTris
        } else {
            val step = triangleCount.toFloat() / maxDebugTris.toFloat()
            val sampled = FloatArray(maxDebugTris * 9)
            for (k in 0 until maxDebugTris) {
                val src = (k * step).toInt().coerceIn(0, triangleCount - 1) * 9
                System.arraycopy(worldTris, src, sampled, k * 9, 9)
            }
            cachedEdgeTris = sampled
        }
    }

    fun debugTriangles(transform: Matrix4): FloatArray {
        syncTransform(transform)
        return cachedEdgeTris
    }

    private fun cellX(wx: Float): Int =
        floor((wx - minX) / cellSizeX).toInt().coerceIn(0, gridCellsX - 1)

    private fun cellZ(wz: Float): Int =
        floor((wz - minZ) / cellSizeZ).toInt().coerceIn(0, gridCellsZ - 1)

    fun overlapsBox(
        transform: Matrix4,
        cx: Float,
        cy: Float,
        cz: Float,
        hx: Float,
        hy: Float,
        hz: Float
    ): Boolean {
        return findBestContact(transform, cx, cy, cz, cx, cy, cz, hx, hy, hz, mode = CONTACT_ANY) != null
    }

    /**
     * Подшаговое разрешение движения динамического тела (эллипсоид, вписанный в hx/hy/hz)
     * против треугольников статичной карты/коробок.
     * - Ориентирует нормали в сторону предыдущего положения тела, чтобы тонкие стены
     *   никогда не выталкивали персонажа в противоположную сторону или насквозь.
     * - Отдельно решает пол/потолок (Y) и стены/коробки (XZ) для чистого скольжения.
     */
    fun resolveDynamicBox(
        transform: Matrix4,
        prevX: Float,
        prevY: Float,
        prevZ: Float,
        curX: Float,
        curY: Float,
        curZ: Float,
        hx: Float,
        hy: Float,
        hz: Float,
        vx: Float,
        vy: Float,
        vz: Float,
        bounce: Float,
        friction: Float,
        dt: Float
    ): MotionResult {
        syncTransform(transform)
        if (triangleCount <= 0 || grid.isEmpty()) {
            return MotionResult(curX, curY, curZ, vx, vy, vz)
        }

        val ehx = hx.coerceAtLeast(1f)
        val ehy = hy.coerceAtLeast(1f)
        val ehz = hz.coerceAtLeast(1f)

        val dx = curX - prevX
        val dy = curY - prevY
        val dz = curZ - prevZ
        val moveLen = sqrt(dx * dx + dy * dy + dz * dz)
        val minHalf = min(ehx, min(ehy, ehz)).coerceAtLeast(2f)
        val maxStepDist = minHalf * 0.45f
        val subSteps = if (moveLen > maxStepDist) {
            ceil(moveLen / maxStepDist).toInt().coerceIn(1, 10)
        } else {
            1
        }

        val e = bounce.coerceIn(0f, 1f)
        val stepDt = dt / subSteps
        val fr = (1f - friction.coerceIn(0f, 1f) * stepDt * 8f).coerceIn(0f, 1f)

        var x = prevX
        var y = prevY
        var z = prevZ
        var outVx = vx
        var outVy = vy
        var outVz = vz

        val stepDx = dx / subSteps
        val stepDy = dy / subSteps
        val stepDz = dz / subSteps

        for (s in 0 until subSteps) {
            val safeX = x
            val safeY = y
            val safeZ = z
            x += stepDx
            y += stepDy
            z += stepDz

            // 1. Сначала пол/потолок (вертикальная поддержка, чтобы персонаж не цеплялся за швы пола)
            for (iter in 0 until 2) {
                val floorHit = findBestContact(
                    transform, safeX, safeY, safeZ, x, y, z, ehx, ehy, ehz, mode = CONTACT_VERTICAL
                ) ?: break
                val isWalkableFloor = floorHit.ny > 0.55f
                if (isWalkableFloor && e <= 0.001f) {
                    // На полу и верхних рёбрах коробок при нулевой упругости выталкиваем только вверх,
                    // чтобы падение на край объекта никогда не отбрасывало игрока вбок или назад.
                    if (floorHit.pushY > 0f) {
                        y += floorHit.pushY
                    }
                    if (outVy < 0f) outVy = 0f
                    outVx *= fr
                    outVz *= fr
                    if (abs(outVx) < 0.5f) outVx = 0f
                    if (abs(outVz) < 0.5f) outVz = 0f
                } else {
                    x += floorHit.pushX
                    y += floorHit.pushY
                    z += floorHit.pushZ
                    val vn = outVx * floorHit.nx + outVy * floorHit.ny + outVz * floorHit.nz
                    if (vn < 0f) {
                        val rest = if (e <= 0.001f || (floorHit.ny > 0.45f && abs(vn) <= 28f)) 0f else e
                        outVx -= (1f + rest) * vn * floorHit.nx
                        outVy -= (1f + rest) * vn * floorHit.ny
                        outVz -= (1f + rest) * vn * floorHit.nz
                        if (floorHit.ny > 0.45f) {
                            outVx *= fr
                            outVz *= fr
                        }
                    }
                }
                if (abs(floorHit.pushY) < 0.02f && abs(floorHit.pushX) < 0.02f && abs(floorHit.pushZ) < 0.02f) break
            }

            // 2. Затем стены и боковые грани коробок (без отбрасывания назад при нулевой упругости)
            val maxWallPush = min(ehx, ehz) * 0.65f
            val stepMoveX = x - safeX
            val stepMoveZ = z - safeZ
            for (iter in 0 until 4) {
                val wallHit = findBestContact(
                    transform, safeX, safeY, safeZ, x, y, z, ehx, ehy, ehz, mode = CONTACT_WALL
                ) ?: break
                var px = wallHit.pushX
                var pz = wallHit.pushZ
                val hLen = sqrt(wallHit.nx * wallHit.nx + wallHit.nz * wallHit.nz)
                val hnx = if (hLen > 0.0001f) wallHit.nx / hLen else 0f
                val hnz = if (hLen > 0.0001f) wallHit.nz / hLen else 0f

                val pLen = sqrt(px * px + pz * pz)
                val localMaxPush = if (e <= 0.001f && hLen > 0.0001f) {
                    val movedIntoWall = (-(stepMoveX * hnx + stepMoveZ * hnz)).coerceAtLeast(0f)
                    min(maxWallPush, maxOf(movedIntoWall + 2.5f, min(ehx, ehz) * 0.12f))
                } else {
                    maxWallPush
                }
                if (pLen > localMaxPush && pLen > 0.0001f) {
                    val sClamp = localMaxPush / pLen
                    px *= sClamp
                    pz *= sClamp
                }
                x += px
                z += pz

                // Нормализуем горизонтальную нормаль стены и гасим скорость В СТОРОНУ стены
                if (hLen > 0.0001f) {
                    val vn = outVx * hnx + outVz * hnz
                    if (vn < 0f) {
                        val rest = if (e > 0.001f && abs(vn) > 25f) e else 0f
                        outVx -= (1f + rest) * vn * hnx
                        outVz -= (1f + rest) * vn * hnz
                    }
                    // Применяем трение вдоль стены, если оно задано, и гасим остаточную микро-скорость
                    if (friction > 0.001f) {
                        outVx *= fr
                        outVz *= fr
                    }
                    if (abs(outVx) < 0.5f) outVx = 0f
                    if (abs(outVz) < 0.5f) outVz = 0f
                }
                if (px * px + pz * pz < 0.0025f) break
            }

            // 3. Финальная проверка, чтобы после бокового сдвига ноги снова не ушли в пол/потолок
            val settleHit = findBestContact(
                transform, safeX, safeY, safeZ, x, y, z, ehx, ehy, ehz, mode = CONTACT_VERTICAL
            )
            if (settleHit != null) {
                if (settleHit.ny > 0.55f && e <= 0.001f) {
                    if (settleHit.pushY > 0f) y += settleHit.pushY
                    if (outVy < 0f) outVy = 0f
                } else {
                    x += settleHit.pushX
                    y += settleHit.pushY
                    z += settleHit.pushZ
                    if (settleHit.ny > 0.45f && outVy < 0f) outVy = 0f
                    if (settleHit.ny < -0.45f && outVy > 0f) outVy = 0f
                }
            }
        }

        return MotionResult(x, y, z, outVx, outVy, outVz)
    }

    private fun markTested(tIdx: Int): Boolean {
        if (tIdx < reusableStamp.size) {
            if (reusableStamp[tIdx] == stampGen) return false
            reusableStamp[tIdx] = stampGen
            return true
        }
        return overflowStamp.add(tIdx)
    }

    private fun findBestContact(
        transform: Matrix4,
        refX: Float,
        refY: Float,
        refZ: Float,
        cx: Float,
        cy: Float,
        cz: Float,
        hx: Float,
        hy: Float,
        hz: Float,
        mode: Int
    ): ContactResult? {
        syncTransform(transform)
        if (triangleCount <= 0 || grid.isEmpty()) return null

        val ehx = hx.coerceAtLeast(1f)
        val ehy = hy.coerceAtLeast(1f)
        val ehz = hz.coerceAtLeast(1f)

        val bMinX = cx - ehx
        val bMaxX = cx + ehx
        val bMinY = cy - ehy
        val bMaxY = cy + ehy
        val bMinZ = cz - ehz
        val bMaxZ = cz + ehz

        if (bMaxX < minX || bMinX > maxX || bMaxY < minY || bMinY > maxY || bMaxZ < minZ || bMinZ > maxZ) {
            return null
        }

        val gx0 = cellX(bMinX)
        val gx1 = cellX(bMaxX)
        val gz0 = cellZ(bMinZ)
        val gz1 = cellZ(bMaxZ)

        val invHx = 1f / ehx
        val invHy = 1f / ehy
        val invHz = 1f / ehz

        var bestPen = 0f
        var bestPushX = 0f
        var bestPushY = 0f
        var bestPushZ = 0f
        var bestNx = 0f
        var bestNy = 1f
        var bestNz = 0f
        var hit = false

        val multiCell = gx0 != gx1 || gz0 != gz1
        if (multiCell) {
            stampGen++
            if (stampGen <= 0) {
                reusableStamp.fill(0)
                stampGen = 1
            }
            overflowStamp.clear()
        }

        val mvx = cx - refX
        val mvy = cy - refY
        val mvz = cz - refZ

        for (gz in gz0..gz1) {
            val row = gz * gridCellsX
            for (gx in gx0..gx1) {
                val cell = grid[row + gx]
                for (tIdx in cell) {
                    if (multiCell && !markTested(tIdx)) continue

                    val b = tIdx * 9
                    val ax = worldTris[b]
                    val ay = worldTris[b + 1]
                    val az = worldTris[b + 2]
                    val bx = worldTris[b + 3]
                    val by = worldTris[b + 4]
                    val bz = worldTris[b + 5]
                    val tx = worldTris[b + 6]
                    val ty = worldTris[b + 7]
                    val tz = worldTris[b + 8]

                    if (max(ax, max(bx, tx)) < bMinX || min(ax, min(bx, tx)) > bMaxX) continue
                    if (max(ay, max(by, ty)) < bMinY || min(ay, min(by, ty)) > bMaxY) continue
                    if (max(az, max(bz, tz)) < bMinZ || min(az, min(bz, tz)) > bMaxZ) continue

                    // Нормализованное пространство единичной сферы вокруг центра тела
                    val nax = (ax - cx) * invHx
                    val nay = (ay - cy) * invHy
                    val naz = (az - cz) * invHz
                    val nbx = (bx - cx) * invHx
                    val nby = (by - cy) * invHy
                    val nbz = (bz - cz) * invHz
                    val ntx = (tx - cx) * invHx
                    val nty = (ty - cy) * invHy
                    val ntz = (tz - cz) * invHz

                    closestPointOnTriangleToOrigin(nax, nay, naz, nbx, nby, nbz, ntx, nty, ntz, tmpVec)
                    val qx = tmpVec.x
                    val qy = tmpVec.y
                    val qz = tmpVec.z
                    val distSq = qx * qx + qy * qy + qz * qz
                    if (distSq >= 1f) continue

                    val dist = sqrt(distSq)
                    // Ближайшая точка на треугольнике в мировых координатах
                    val cpx = cx + qx * ehx
                    val cpy = cy + qy * ehy
                    val cpz = cz + qz * ehz

                    // Направление к предыдущей (безопасной) позиции — защищает от пролёта и отталкивания назад
                    val toRefX = refX - cpx
                    val toRefY = refY - cpy
                    val toRefZ = refZ - cpz
                    val toRefLenSq = toRefX * toRefX + toRefY * toRefY + toRefZ * toRefZ

                    var dnx: Float
                    var dny: Float
                    var dnz: Float
                    var penNorm: Float

                    if (dist > 0.0005f) {
                        dnx = -qx / dist
                        dny = -qy / dist
                        dnz = -qz / dist
                        penNorm = 1f - dist

                        // Переворачиваем нормаль ТОЛЬКО если отрезок движения (ref -> cur) реально пересёк плоскость треугольника
                        val ux = bx - ax; val uy = by - ay; val uz = bz - az
                        val vx = tx - ax; val vy = ty - ay; val vz = tz - az
                        val fnx = uy * vz - uz * vy
                        val fny = uz * vx - ux * vz
                        val fnz = ux * vy - uy * vx
                        val fl = sqrt(fnx * fnx + fny * fny + fnz * fnz)
                        if (fl > 0.00001f) {
                            val invFl = 1f / fl
                            val pnx = fnx * invFl
                            val pny = fny * invFl
                            val pnz = fnz * invFl
                            val refPlaneDist = pnx * (refX - ax) + pny * (refY - ay) + pnz * (refZ - az)
                            val curPlaneDist = pnx * (cx - ax) + pny * (cy - ay) + pnz * (cz - az)
                            val crossedPlane = (refPlaneDist > 0.1f && curPlaneDist < -0.1f) ||
                                (refPlaneDist < -0.1f && curPlaneDist > 0.1f)
                            if (crossedPlane && toRefLenSq > 0.0001f) {
                                val refSide = dnx * (toRefX * invHx) + dny * (toRefY * invHy) + dnz * (toRefZ * invHz)
                                if (refSide < -0.1f) {
                                    dnx = -dnx; dny = -dny; dnz = -dnz
                                    penNorm = dist.coerceAtMost(0.55f)
                                }
                            }
                        }
                    } else {
                        // Центр практически на самой грани: берём нормаль треугольника и направляем к refPos
                        val ux = bx - ax; val uy = by - ay; val uz = bz - az
                        val vx = tx - ax; val vy = ty - ay; val vz = tz - az
                        var fnx = uy * vz - uz * vy
                        var fny = uz * vx - ux * vz
                        var fnz = ux * vy - uy * vx
                        val fl = sqrt(fnx * fnx + fny * fny + fnz * fnz)
                        if (fl <= 0.00001f) continue
                        fnx /= fl; fny /= fl; fnz /= fl
                        val refDot = fnx * toRefX + fny * toRefY + fnz * toRefZ
                        if (refDot < 0f || (abs(refDot) < 0.0001f && fny < 0f)) {
                            fnx = -fnx; fny = -fny; fnz = -fnz
                        }
                        dnx = fnx * ehx; dny = fny * ehy; dnz = fnz * ehz
                        val dl = sqrt(dnx * dnx + dny * dny + dnz * dnz).coerceAtLeast(0.0001f)
                        dnx /= dl; dny /= dl; dnz /= dl
                        penNorm = 1f
                    }

                    // Мировая нормаль контакта
                    val wnxRaw = dnx * invHx
                    val wnyRaw = dny * invHy
                    val wnzRaw = dnz * invHz
                    val wLen = sqrt(wnxRaw * wnxRaw + wnyRaw * wnyRaw + wnzRaw * wnzRaw).coerceAtLeast(0.0001f)
                    val wnx = wnxRaw / wLen
                    val wny = wnyRaw / wLen
                    val wnz = wnzRaw / wLen

                    val isFloorOrCeil = abs(wny) > 0.55f
                    // Вычисляем реальный наклон грани треугольника, чтобы рёбра вертикальных стен
                    // не срабатывали как «пол» и не замораживали гравитацию в неподвижном состоянии.
                    val fux = bx - ax; val fuy = by - ay; val fuz = bz - az
                    val fvx = tx - ax; val fvy = ty - ay; val fvz = tz - az
                    val cnx = fuy * fvz - fuz * fvy
                    val cny = fuz * fvx - fux * fvz
                    val cnz = fux * fvy - fuy * fvx
                    val cl = sqrt(cnx * cnx + cny * cny + cnz * cnz)
                    val absFaceNy = if (cl > 0.00001f) abs(cny / cl) else 0f

                    if (mode == CONTACT_VERTICAL) {
                        if (!isFloorOrCeil) continue
                        // Игнорируем вертикальные стены/боковины, кроме случая когда центр тела строго над/под узким ребром
                        if (absFaceNy < 0.45f && !(abs(qy) > 0.88f && abs(wny) > 0.88f)) continue
                    }
                    if (mode == CONTACT_WALL) {
                        if (isFloorOrCeil) continue
                        if (absFaceNy > 0.65f) continue
                        // Контакты в нижней части эллипсоида (край коробки/ступенька при прыжке) не считаем стеной
                        if (qy < -0.55f && wny > 0.1f) continue
                    }

                    // Ограничиваем разовый сдвиг, чтобы стыки и углы никогда не отбрасывали игрока от стены
                    val clampedPen = penNorm.coerceIn(0f, 1.0f)
                    val px = dnx * clampedPen * ehx
                    val py = dny * clampedPen * ehy
                    val pz = dnz * clampedPen * ehz
                    val penWorld = sqrt(px * px + py * py + pz * pz)

                    if (!hit || penWorld > bestPen) {
                        bestPen = penWorld
                        bestPushX = px
                        bestPushY = py
                        bestPushZ = pz
                        bestNx = wnx
                        bestNy = wny
                        bestNz = wnz
                        hit = true
                    }
                }
            }
        }

        return if (hit) {
            ContactResult(bestPushX, bestPushY, bestPushZ, bestNx, bestNy, bestNz)
        } else {
            null
        }
    }

    companion object {
        private const val MAX_COLLIDER_TRIS = 150000
        private const val CONTACT_ANY = 0
        private const val CONTACT_VERTICAL = 1
        private const val CONTACT_WALL = 2

        /** Создаёт треугольный коллайдер напрямую из разобранного .obj. */
        fun fromParsedObj(parsed: ParsedObjModel): StaticMeshCollider? {
            var totalTris = 0
            for (part in parsed.parts) {
                totalTris += part.vertexCount / 3
            }
            if (totalTris <= 0) return null
            val step = if (totalTris > MAX_COLLIDER_TRIS) (totalTris.toFloat() / MAX_COLLIDER_TRIS) else 1f
            val outCount = min(totalTris, MAX_COLLIDER_TRIS)
            val tris = FloatArray(outCount * 9)
            var outIdx = 0
            var triCursor = 0
            var nextSample = 0f
            for (part in parsed.parts) {
                val verts = part.vertices
                val count = part.vertexCount / 3
                for (t in 0 until count) {
                    if (step <= 1f || triCursor >= nextSample.toInt()) {
                        if (outIdx + 9 <= tris.size) {
                            val b = t * 24
                            val ax = verts[b]; val ay = verts[b + 1]; val az = verts[b + 2]
                            val bx = verts[b + 8]; val by = verts[b + 9]; val bz = verts[b + 10]
                            val cx = verts[b + 16]; val cy = verts[b + 17]; val cz = verts[b + 18]
                            if (!isDegenerate(ax, ay, az, bx, by, bz, cx, cy, cz)) {
                                tris[outIdx++] = ax; tris[outIdx++] = ay; tris[outIdx++] = az
                                tris[outIdx++] = bx; tris[outIdx++] = by; tris[outIdx++] = bz
                                tris[outIdx++] = cx; tris[outIdx++] = cy; tris[outIdx++] = cz
                            }
                        }
                        if (step > 1f) nextSample += step
                    }
                    triCursor++
                }
            }
            val finalTris = if (outIdx == tris.size) tris else tris.copyOf(outIdx)
            return if (finalTris.size >= 9) StaticMeshCollider(finalTris) else null
        }

        /**
         * Создаёт треугольный коллайдер из ModelInstance (.glb, .gltf, .g3db, .g3dj).
         * Вызывает calculateTransforms() на единичной корневой матрице, чтобы все вложенные
         * узлы (ящики, коробки, мелкий декор) оказались в своих точных локальных координатах.
         * Если треугольников больше MAX_COLLIDER_TRIS, делает равномерную выборку по ВСЕМ узлам,
         * а не обрезает конец модели.
         */
        fun fromModelInstance(inst: ModelInstance): StaticMeshCollider? {
            val savedTransform = Matrix4(inst.transform)
            return try {
                inst.transform.idt()
                inst.calculateTransforms()

                data class PartRef(
                    val nodeGlobal: Matrix4,
                    val mesh: com.badlogic.gdx.graphics.Mesh,
                    val offset: Int,
                    val size: Int,
                    val primType: Int,
                    val triCount: Int
                )

                val parts = ArrayList<PartRef>()
                var totalTris = 0

                fun collectNode(node: Node) {
                    val global = Matrix4(node.globalTransform)
                    for (part in node.parts) {
                        val mp = part.meshPart
                        val mesh = mp.mesh ?: continue
                        val count = when (mp.primitiveType) {
                            GL20.GL_TRIANGLES -> mp.size / 3
                            GL20.GL_TRIANGLE_STRIP, GL20.GL_TRIANGLE_FAN -> (mp.size - 2).coerceAtLeast(0)
                            else -> 0
                        }
                        if (count <= 0) continue
                        parts.add(PartRef(global, mesh, mp.offset, mp.size, mp.primitiveType, count))
                        totalTris += count
                    }
                    for (child in node.children) {
                        collectNode(child)
                    }
                }

                for (node in inst.nodes) {
                    collectNode(node)
                }
                if (totalTris <= 0) return null

                val step = if (totalTris > MAX_COLLIDER_TRIS) totalTris.toFloat() / MAX_COLLIDER_TRIS else 1f
                val buf = FloatArrayBuilder(min(totalTris, MAX_COLLIDER_TRIS) * 9)
                val tmp = Vector3()
                val meshVertCache = HashMap<com.badlogic.gdx.graphics.Mesh, FloatArray>()

                var triCursor = 0
                var nextSample = 0f

                fun emitTri(
                    verts: FloatArray, stride: Int, posOffset: Int, numVerts: Int,
                    mat: Matrix4, i0: Int, i1: Int, i2: Int
                ) {
                    if (step > 1f && triCursor < nextSample.toInt()) {
                        triCursor++
                        return
                    }
                    if (step > 1f) nextSample += step
                    triCursor++
                    if (i0 !in 0 until numVerts || i1 !in 0 until numVerts || i2 !in 0 until numVerts) return

                    var o = i0 * stride + posOffset
                    tmp.set(verts[o], verts[o + 1], verts[o + 2]).mul(mat)
                    val ax = tmp.x; val ay = tmp.y; val az = tmp.z

                    o = i1 * stride + posOffset
                    tmp.set(verts[o], verts[o + 1], verts[o + 2]).mul(mat)
                    val bx = tmp.x; val by = tmp.y; val bz = tmp.z

                    o = i2 * stride + posOffset
                    tmp.set(verts[o], verts[o + 1], verts[o + 2]).mul(mat)
                    val cx = tmp.x; val cy = tmp.y; val cz = tmp.z

                    if (!isDegenerate(ax, ay, az, bx, by, bz, cx, cy, cz)) {
                        buf.addTri(ax, ay, az, bx, by, bz, cx, cy, cz)
                    }
                }

                for (p in parts) {
                    val mesh = p.mesh
                    val posAttr = mesh.vertexAttributes.findByUsage(VertexAttributes.Usage.Position) ?: continue
                    val posOffset = posAttr.offset / 4
                    val stride = mesh.vertexAttributes.vertexSize / 4
                    val numVerts = mesh.numVertices
                    if (numVerts <= 0 || stride <= 0) continue

                    val verts = meshVertCache.getOrPut(mesh) {
                        FloatArray(numVerts * stride).also { mesh.getVertices(it) }
                    }

                    val hasIndices = mesh.numIndices > 0
                    val safeSize = if (hasIndices) {
                        min(p.size, (mesh.numIndices - p.offset).coerceAtLeast(0))
                    } else {
                        min(p.size, (numVerts - p.offset).coerceAtLeast(0))
                    }
                    if (safeSize < 3) continue

                    val indices: ShortArray? = if (hasIndices) {
                        ShortArray(safeSize).also { mesh.getIndices(p.offset, safeSize, it, 0) }
                    } else {
                        null
                    }

                    fun idxAt(k: Int): Int = if (indices != null) {
                        indices[k].toInt() and 0xFFFF
                    } else {
                        p.offset + k
                    }

                    when (p.primType) {
                        GL20.GL_TRIANGLES -> {
                            var k = 0
                            while (k + 2 < safeSize && buf.triCount < MAX_COLLIDER_TRIS) {
                                emitTri(verts, stride, posOffset, numVerts, p.nodeGlobal, idxAt(k), idxAt(k + 1), idxAt(k + 2))
                                k += 3
                            }
                        }
                        GL20.GL_TRIANGLE_STRIP -> {
                            var k = 0
                            while (k + 2 < safeSize && buf.triCount < MAX_COLLIDER_TRIS) {
                                if (k % 2 == 0) {
                                    emitTri(verts, stride, posOffset, numVerts, p.nodeGlobal, idxAt(k), idxAt(k + 1), idxAt(k + 2))
                                } else {
                                    emitTri(verts, stride, posOffset, numVerts, p.nodeGlobal, idxAt(k + 1), idxAt(k), idxAt(k + 2))
                                }
                                k++
                            }
                        }
                        GL20.GL_TRIANGLE_FAN -> {
                            val root = idxAt(0)
                            var k = 1
                            while (k + 1 < safeSize && buf.triCount < MAX_COLLIDER_TRIS) {
                                emitTri(verts, stride, posOffset, numVerts, p.nodeGlobal, root, idxAt(k), idxAt(k + 1))
                                k++
                            }
                        }
                    }
                }

                val tris = buf.toArray()
                if (tris.size >= 9) StaticMeshCollider(tris) else null
            } catch (_: Exception) {
                null
            } finally {
                inst.transform.set(savedTransform)
                inst.calculateTransforms()
            }
        }

        private fun isDegenerate(
            ax: Float, ay: Float, az: Float,
            bx: Float, by: Float, bz: Float,
            cx: Float, cy: Float, cz: Float
        ): Boolean {
            val ux = bx - ax; val uy = by - ay; val uz = bz - az
            val vx = cx - ax; val vy = cy - ay; val vz = cz - az
            val nx = uy * vz - uz * vy
            val ny = uz * vx - ux * vz
            val nz = ux * vy - uy * vx
            return nx * nx + ny * ny + nz * nz < 1e-10f
        }

        private class FloatArrayBuilder(cap: Int = 9 * 128) {
            private var data = FloatArray(cap)
            private var size = 0
            val triCount: Int get() = size / 9

            fun addTri(
                ax: Float, ay: Float, az: Float,
                bx: Float, by: Float, bz: Float,
                cx: Float, cy: Float, cz: Float
            ) {
                if (size + 9 > data.size) {
                    data = data.copyOf(max(data.size * 2, size + 9))
                }
                data[size++] = ax; data[size++] = ay; data[size++] = az
                data[size++] = bx; data[size++] = by; data[size++] = bz
                data[size++] = cx; data[size++] = cy; data[size++] = cz
            }

            fun toArray(): FloatArray = data.copyOf(size)
        }

        /**
         * Ближайшая точка на треугольнике (a, b, c) к точке P=(0,0,0).
         * Адаптация Ericson "Real-Time Collision Detection" §5.1.5 без аллокаций.
         */
        private fun closestPointOnTriangleToOrigin(
            ax: Float, ay: Float, az: Float,
            bx: Float, by: Float, bz: Float,
            cx: Float, cy: Float, cz: Float,
            out: Vector3
        ) {
            val abx = bx - ax; val aby = by - ay; val abz = bz - az
            val acx = cx - ax; val acy = cy - ay; val acz = cz - az
            val apx = -ax; val apy = -ay; val apz = -az
            val d1 = abx * apx + aby * apy + abz * apz
            val d2 = acx * apx + acy * apy + acz * apz
            if (d1 <= 0f && d2 <= 0f) {
                out.set(ax, ay, az); return
            }

            val bpx = -bx; val bpy = -by; val bpz = -bz
            val d3 = abx * bpx + aby * bpy + abz * bpz
            val d4 = acx * bpx + acy * bpy + acz * bpz
            if (d3 >= 0f && d4 <= d3) {
                out.set(bx, by, bz); return
            }

            val vc = d1 * d4 - d3 * d2
            if (vc <= 0f && d1 >= 0f && d3 <= 0f) {
                val v = d1 / (d1 - d3)
                out.set(ax + v * abx, ay + v * aby, az + v * abz); return
            }

            val cpx = -cx; val cpy = -cy; val cpz = -cz
            val d5 = abx * cpx + aby * cpy + abz * cpz
            val d6 = acx * cpx + acy * cpy + acz * cpz
            if (d6 >= 0f && d5 <= d6) {
                out.set(cx, cy, cz); return
            }

            val vb = d5 * d2 - d1 * d6
            if (vb <= 0f && d2 >= 0f && d6 <= 0f) {
                val w = d2 / (d2 - d6)
                out.set(ax + w * acx, ay + w * acy, az + w * acz); return
            }

            val va = d3 * d6 - d5 * d4
            if (va <= 0f && (d4 - d3) >= 0f && (d5 - d6) >= 0f) {
                val w = (d4 - d3) / ((d4 - d3) + (d5 - d6))
                out.set(bx + w * (cx - bx), by + w * (cy - by), bz + w * (cz - bz)); return
            }

            val denom = 1f / (va + vb + vc)
            val v = vb * denom
            val w = vc * denom
            out.set(ax + abx * v + acx * w, ay + aby * v + acy * w, az + abz * v + acz * w)
        }
    }
}
