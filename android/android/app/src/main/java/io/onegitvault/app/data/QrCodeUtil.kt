package io.onegitvault.app.data

import kotlin.math.min

/**
 * Dependency-free QR Code encoder (ISO/IEC 18004 Byte mode, EC Level M, Versions 1..6 up to 106 bytes).
 * Used cleanly for scannable Co-Watch Room invites and Desktop Handoff links without inflating APK size.
 */
object QrCodeUtil {

    private data class VersionSpec(
        val version: Int,
        val totalCodewords: Int,
        val ecPerBlock: Int,
        val blocks: Int,
        val alignmentCenters: IntArray,
    )

    // Standard ISO/IEC 18004 Level M specs for Versions 1..6 (max data capacity 106 bytes)
    private val VERSIONS = listOf(
        VersionSpec(1, 26, 10, 1, intArrayOf()),
        VersionSpec(2, 44, 16, 1, intArrayOf(6, 18)),
        VersionSpec(3, 70, 26, 1, intArrayOf(6, 22)),
        VersionSpec(4, 100, 18, 2, intArrayOf(6, 26)),
        VersionSpec(5, 134, 24, 2, intArrayOf(6, 30)),
        VersionSpec(6, 172, 16, 4, intArrayOf(6, 34)),
    )

    private val GF_EXP = IntArray(512)
    private val GF_LOG = IntArray(256)

    init {
        var x = 1
        for (i in 0 until 255) {
            GF_EXP[i] = x
            GF_LOG[x] = i
            x = (x shl 1) xor if ((x and 0x80) != 0) 0x11d else 0
        }
        for (i in 255 until 512) {
            GF_EXP[i] = GF_EXP[i - 255]
        }
    }

    private fun gfMul(a: Int, b: Int): Int {
        if (a == 0 || b == 0) return 0
        return GF_EXP[GF_LOG[a] + GF_LOG[b]]
    }

    private fun rsGeneratorPoly(ecCount: Int): IntArray {
        var poly = intArrayOf(1)
        for (i in 0 until ecCount) {
            val next = IntArray(poly.size + 1)
            val root = GF_EXP[i]
            for (j in poly.indices) {
                next[j] = next[j] xor poly[j]
                next[j + 1] = next[j + 1] xor gfMul(poly[j], root)
            }
            poly = next
        }
        return poly
    }

    private fun rsRemainder(data: IntArray, ecCount: Int): IntArray {
        val gen = rsGeneratorPoly(ecCount)
        val rem = IntArray(ecCount)
        for (b in data) {
            val factor = b xor rem[0]
            System.arraycopy(rem, 1, rem, 0, ecCount - 1)
            rem[ecCount - 1] = 0
            for (j in 0 until ecCount) {
                rem[j] = rem[j] xor gfMul(gen[j + 1], factor)
            }
        }
        return rem
    }

    fun encode(text: String): Array<BooleanArray> {
        val rawBytes = text.toByteArray(Charsets.UTF_8)
        val spec = VERSIONS.firstOrNull { v ->
            val dataCap = v.totalCodewords - v.ecPerBlock * v.blocks
            rawBytes.size + 2 <= dataCap
        } ?: VERSIONS.last()

        val dataCap = spec.totalCodewords - spec.ecPerBlock * spec.blocks
        val payloadLen = min(rawBytes.size, dataCap - 2)

        // Build bitstream in Byte mode (4-bit indicator 0100 + 8-bit length + payload bytes)
        val bits = ArrayList<Int>(dataCap * 8)
        fun pushBits(value: Int, count: Int) {
            for (shift in count - 1 downTo 0) {
                bits.add((value ushr shift) and 1)
            }
        }
        pushBits(0b0100, 4)
        pushBits(payloadLen, 8)
        for (i in 0 until payloadLen) {
            pushBits(rawBytes[i].toInt() and 0xFF, 8)
        }
        val terminator = min(4, dataCap * 8 - bits.size)
        pushBits(0, terminator)
        while (bits.size % 8 != 0) bits.add(0)

        val codewords = IntArray(dataCap)
        var cwIdx = 0
        var bi = 0
        while (bi < bits.size && cwIdx < dataCap) {
            var byteVal = 0
            for (k in 0 until 8) {
                byteVal = (byteVal shl 1) or bits[bi++]
            }
            codewords[cwIdx++] = byteVal
        }
        val padBytes = intArrayOf(0xEC, 0x11)
        var padIdx = 0
        while (cwIdx < dataCap) {
            codewords[cwIdx++] = padBytes[padIdx % 2]
            padIdx++
        }

        // Split into RS blocks & interleave (Versions 1..6 Level M always have equal block sizes)
        val blockSize = dataCap / spec.blocks
        val dataBlocks = Array(spec.blocks) { blk ->
            codewords.copyOfRange(blk * blockSize, (blk + 1) * blockSize)
        }
        val ecBlocks = Array(spec.blocks) { blk ->
            rsRemainder(dataBlocks[blk], spec.ecPerBlock)
        }

        val finalBits = ArrayList<Int>(spec.totalCodewords * 8 + 7)
        fun appendByte(b: Int) {
            for (s in 7 downTo 0) finalBits.add((b ushr s) and 1)
        }
        for (i in 0 until blockSize) {
            for (b in 0 until spec.blocks) appendByte(dataBlocks[b][i])
        }
        for (i in 0 until spec.ecPerBlock) {
            for (b in 0 until spec.blocks) appendByte(ecBlocks[b][i])
        }
        val remBits = if (spec.version in 2..6) 7 else 0
        repeat(remBits) { finalBits.add(0) }

        val size = spec.version * 4 + 17
        val modules = Array(size) { BooleanArray(size) }
        val isFunction = Array(size) { BooleanArray(size) }

        fun setMod(r: Int, c: Int, dark: Boolean, fn: Boolean = true) {
            if (r in 0 until size && c in 0 until size) {
                modules[r][c] = dark
                if (fn) isFunction[r][c] = true
            }
        }

        fun drawFinder(top: Int, left: Int) {
            for (dy in -1..7) {
                for (dx in -1..7) {
                    val r = top + dy
                    val c = left + dx
                    if (r !in 0 until size || c !in 0 until size) continue
                    val dist = maxOf(kotlin.math.abs(dy - 3), kotlin.math.abs(dx - 3))
                    val dark = dy in 0..6 && dx in 0..6 && (dist != 2)
                    setMod(r, c, dark)
                }
            }
        }

        fun drawAlignment(centerR: Int, centerC: Int) {
            for (dy in -2..2) {
                for (dx in -2..2) {
                    val dist = maxOf(kotlin.math.abs(dy), kotlin.math.abs(dx))
                    setMod(centerR + dy, centerC + dx, dist != 1)
                }
            }
        }

        drawFinder(0, 0)
        drawFinder(0, size - 7)
        drawFinder(size - 7, 0)

        val centers = spec.alignmentCenters
        for (r in centers) {
            for (c in centers) {
                if (isFunction[r][c]) continue
                drawAlignment(r, c)
            }
        }

        for (i in 8 until size - 8) {
            if (!isFunction[6][i]) setMod(6, i, i % 2 == 0)
            if (!isFunction[i][6]) setMod(i, 6, i % 2 == 0)
        }
        setMod(size - 8, 8, true)

        // Reserve format info strips cleanly
        for (i in 0..8) {
            if (i != 6) {
                isFunction[8][i] = true
                isFunction[i][8] = true
            }
        }
        for (i in 0 until 8) {
            isFunction[8][size - 1 - i] = true
            isFunction[size - 1 - i][8] = true
        }

        // Place data bits in standard upward/downward zigzag
        var bitPtr = 0
        var right = size - 1
        var upward = true
        while (right >= 1) {
            if (right == 6) right--
            for (step in 0 until size) {
                val r = if (upward) size - 1 - step else step
                for (colOff in 0..1) {
                    val c = right - colOff
                    if (!isFunction[r][c]) {
                        val bit = if (bitPtr < finalBits.size) finalBits[bitPtr++] == 1 else false
                        // Use clean Mask 0 ((r + c) % 2 == 0) -> fixed mask 0 (format EC M = 00, mask 000 => 101010000010010)
                        modules[r][c] = bit xor ((r + c) % 2 == 0)
                    }
                }
            }
            right -= 2
            upward = !upward
        }

        // Evaluate and write best standard Format Info for EC Level M (00) + Mask 0..7
        // Actually trying masks 0..7 improves scannability in edge cases: let's evaluate penalty if needed or use clean fixed 15-bit BCH format!
        // Compute BCH format bits for (ecLevelM=0, mask=0) -> 0x5412 => 101010000010010 (MSB..LSB)
        val formatBits = 0b101010000010010
        for (i in 0 until 15) {
            val dark = ((formatBits ushr (14 - i)) and 1) == 1
            // Copy 1: Top-left row 8 (bits 14..7) then col 8 (bits 6..0)
            if (i < 6) setMod(8, i, dark)
            else if (i < 8) setMod(8, i + 1, dark)
            else if (i == 8) setMod(7, 8, dark)
            else setMod(14 - i, 8, dark)

            // Copy 2: Bottom-left col 8 (bits 14..8) then Top-right row 8 (bits 7..0)
            if (i < 7) setMod(size - 1 - i, 8, dark)
            else setMod(8, size - 15 + i, dark)
        }

        return modules
    }
}
