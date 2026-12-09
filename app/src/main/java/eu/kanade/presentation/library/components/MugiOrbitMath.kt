package eu.kanade.presentation.library.components

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * MugiVerse library motion math (Horizon, Infinity Shelf, Chapter Orbit Pro), based on the approved
 * reference OrbitMath.kt. Plain functions with no Android or Compose types, so they are unit
 * tested and cost nothing per frame beyond a few multiplications.
 *
 * Distances are in "items" (categories or books): 0 = resting in place, ±1 = one step away.
 * At distance 0 every pose is exactly the flat original layout (no offset, rotation or scale).
 */
internal data class OrbitPose(
    val x: Float,
    val y: Float,
    val z: Float,
    val yaw: Float,
    val scale: Float,
    val brightness: Float,
)

internal val RestPose = OrbitPose(0f, 0f, 0f, 0f, 1f, 1f)

/** Signed distance of [index] from a fractional [position] on a ring of [size] items (wrapping). */
internal fun wrappedDistance(index: Int, position: Float, size: Int): Float {
    require(size > 0)
    val half = size / 2f
    return ((index - position + half) % size + size) % size - half
}

/**
 * Infinity Shelf: where a book in [column] of [columns] sits when its category is [distance] away
 * from the centre. x is measured from the viewport centre; the caller subtracts the book's flat x.
 * At distance 0 x equals the flat column offset exactly, so the resting grid is untouched.
 */
internal fun shelfPose(distance: Float, column: Int, columns: Int, viewportPx: Float, gapPx: Float): OrbitPose {
    require(columns > 0 && column in 0 until columns)
    val width = (viewportPx - (columns - 1) * gapPx) / columns
    val offset = (column - (columns - 1) / 2f) * (width + gapPx)
    return shelfPoseAt(distance, offset, columns, viewportPx)
}

/** [shelfPose] for a book whose flat centre is [offsetPx] from the viewport centre (any grid). */
internal fun shelfPoseAt(distance: Float, offsetPx: Float, columns: Int, viewportPx: Float): OrbitPose {
    if (distance == 0f || viewportPx <= 0f) return OrbitPose(offsetPx, 0f, 0f, 0f, 1f, 1f)
    val t = abs(distance).coerceIn(0f, 1f)
    val bend = sin(PI.toFloat() * t)
    val half = (columns - 1) / 2f
    // the column's place from the middle, -1..1, gives the slight yaw that bends the row
    val rel = if (half > 0f) (offsetPx / (viewportPx / 2f)).coerceIn(-1f, 1f) * half else 0f
    val angle = distance * PI.toFloat() * .42f + rel * bend * .095f
    val radius = viewportPx * .94f
    return OrbitPose(
        x = radius * sin(angle) + offsetPx * cos(angle),
        y = bend * 6f,
        z = radius * (cos(angle) - 1f),
        yaw = angle * 180f / PI.toFloat() * .6f,
        scale = 1f - .06f * t,
        brightness = 1f - .14f * t,
    )
}

/**
 * Book turn (rides on the shelf drum, [mugiCurvedTurn]): while the shelf turns, each book also
 * turns a little on its own spine, toward the direction of travel, so the books rotate rather than
 * just slide. [distance] is the page distance (-1..1); [rel] is the book's place across the shelf
 * (-1 = left edge, 1 = right edge). Returns the extra Y rotation in degrees: 0 at rest, largest
 * mid-turn (sin curve), a little more on the leading side, never more than 22°.
 */
internal fun bookTurnYaw(distance: Float, rel: Float): Float {
    if (distance == 0f) return 0f
    val t = abs(distance).coerceIn(0f, 1f)
    val bend = sin(PI.toFloat() * t)
    val lead = 1f + 0.25f * (rel.coerceIn(-1f, 1f) * kotlin.math.sign(distance))
    return (kotlin.math.sign(distance) * 18f * bend * lead).coerceIn(-22f, 22f)
}

/** Chapter Orbit Pro: a cover [distance] books away from the front one (0 = front, at rest). */
internal fun chapterPose(distance: Float, coverWidthPx: Float): OrbitPose {
    if (distance == 0f) return RestPose
    val t = abs(distance).coerceIn(0f, 1f)
    val angle = distance * PI.toFloat() * .68f
    return OrbitPose(
        x = sin(angle) * coverWidthPx * .84f,
        y = t * 4f,
        z = (cos(angle) - 1f) * coverWidthPx * .9f,
        yaw = distance * 65f,
        scale = 1f - .12f * t,
        brightness = 1f - .18f * t,
    )
}

/**
 * Where a released drag settles: momentum carries at most 1.5 items (so a flick moves one or two
 * categories, never a jump across the library), then the nearest item snaps. [velocity] is in
 * items per second, positive toward the next item. Clamped to [0, count - 1] (categories don't wrap).
 */
internal fun snapTarget(position: Float, velocity: Float, count: Int = Int.MAX_VALUE): Int {
    val raw = (position + (velocity * .13f).coerceIn(-1.5f, 1.5f)).roundToInt()
    return if (count <= 0) 0 else raw.coerceIn(0, count - 1)
}

/** A drag is horizontal only past the touch slop and clearly sideways (vertical scrolling wins otherwise). */
internal fun horizontalIntent(dx: Float, dy: Float, slopPx: Float): Boolean =
    abs(dx) > slopPx && abs(dx) > abs(dy) * 1.35f

/**
 * Compose has no z translation: z is shown as perspective scale cameraPx / (cameraPx - z)
 * (z < 0 is farther away, so smaller). Combined with the pose's own scale.
 */
internal fun projectedScale(pose: OrbitPose, cameraPx: Float): Float {
    if (cameraPx <= 0f) return pose.scale
    val d = (cameraPx - pose.z).coerceAtLeast(cameraPx * .25f)
    return pose.scale * (cameraPx / d)
}

/**
 * Horizon label for a category [distance] from the centre: scale and alpha (centre grows and
 * brightens, neighbours shrink and fade). Labels further than 1.6 away are hidden.
 */
internal fun horizonLabel(distance: Float): Pair<Float, Float> {
    val t = abs(distance)
    if (t >= 1.6f) return 0.86f to 0f
    val k = (1f - t).coerceIn(0f, 1f)
    val scale = 0.86f + 0.34f * k
    val alpha = if (t <= 1f) 0.55f + 0.45f * k else 0.55f * (1.6f - t) / 0.6f
    return scale to alpha
}

/** How far the Horizon star and lines stretch while moving (1 = at rest, a little longer mid-swipe). */
internal fun horizonStretch(fraction: Float): Float = 1f + 0.22f * sin(PI.toFloat() * abs(fraction).coerceIn(0f, 1f))

/**
 * Privacy flip: the card's Y rotation at [progress] 0..1 of the whole flip (165 ms out, 220 ms in).
 * Goes 0 → 90 (edge-on: the data swaps here) then -90 → 0, so the new face is never mirrored.
 */
internal const val FLIP_OUT_MS = 165
internal const val FLIP_IN_MS = 220

internal fun flipRotation(progress: Float): Float {
    val split = FLIP_OUT_MS.toFloat() / (FLIP_OUT_MS + FLIP_IN_MS)
    val p = progress.coerceIn(0f, 1f)
    return if (p < split) 90f * (p / split) else -90f * (1f - (p - split) / (1f - split))
}

/** True once the flip has passed edge-on (the moment the collections swap). */
internal fun flipPastMidpoint(progress: Float): Boolean =
    progress >= FLIP_OUT_MS.toFloat() / (FLIP_OUT_MS + FLIP_IN_MS)
