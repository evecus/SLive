package com.slive.core.sign

import kotlin.random.Random

/**
 * 抖音 a_bogus 签名，逐行移植自 MyDouyin internal/sign（abogus.go / sm3.go），
 * 其算法源自 Apache-2.0 的 Evil0ctal/Douyin_TikTok_Download_API（bdms.js 1.0.1.19-fix.01）。
 */
object ABogus {
    private const val SALT = "dhzx"
    private const val PAGE_ID = 6241L
    private const val AID = 6383L
    private const val FORTNIGHT_EPOCH = 1_721_836_800_000L
    private const val ALPHABET_S3 = "ckdp1h4ZKsUB80/Mfvw36XIgR25+WQAlEi7NLboqYTOPuzmFjJnryx9HVGDaStCe"
    private const val ALPHABET_S4 = "Dkdpgh2ZmsQB80/MfvV36XI1R45-WUAlEixNLwoqYTOPuzKFjJnry79HbGcaStCe"
    private const val BROWSER_INFO = "1920|947|1920|1032|1920|1032|1920|1080|Win32"

    private val noiseMasks = intArrayOf(0x91, 0x42, 0x2C)
    private val dataMasks = intArrayOf(0x6E, 0xBD, 0xD3)
    private val fieldOrder = intArrayOf(
        34, 44, 56, 61, 73, 29, 70, 45, 35, 49, 38, 66, 51, 68, 28, 48, 64, 47, 30, 71,
        26, 55, 31, 69, 59, 40, 62, 63, 27, 72, 41, 74, 57, 52, 42, 39, 33, 67, 53, 43,
        65, 46, 36, 24, 60, 32, 79, 80, 84, 85,
    )

    /** [query] 为不含 a_bogus 的查询串；GET 请求 [body] 为空 */
    fun sign(
        query: String,
        userAgent: String,
        body: String = "",
        now: Long = System.currentTimeMillis(),
        rand: (Int) -> Int = { Random.nextInt(it) },
    ): String {
        val f = fields(query, userAgent, body, now)

        val version = ArrayList<Int>()
        version += maskPair(1, 0, -1, -1, rand)
        var probe = rand(240)
        if (probe > 109) probe += probe % 2 + 1
        val high = (rand(255) and 0x4D) or 0xB2
        version += maskPair(1, 0, probe, high, rand)

        var checksum = 0
        for (b in version) checksum = checksum xor b
        val plain = ArrayList<Int>(128)
        for (n in fieldOrder) {
            checksum = checksum xor f[n]
            plain += f[n]
        }
        plain += jsBytes(BROWSER_INFO)
        plain += jsBytes("${(now + 3) and 0xFF},")
        plain += checksum

        val header = maskPair(3, 82, -1, rand(40), rand)
        val sealed = rc4(intArrayOf(0xD3), (version + expandNoise(plain, rand)).toIntArray())
        return b64(header.toIntArray() + sealed, ALPHABET_S4)
    }

    private fun fields(query: String, userAgent: String, body: String, now: Long): IntArray {
        val qd = digestTwice(query)
        val bd = digestTwice(body)
        val encrypted = rc4(intArrayOf(0, 1, 14), jsBytes(userAgent.trim()).toIntArray())
        val ud = sm3(b64(encrypted, ALPHABET_S3).toByteArray(Charsets.UTF_8))

        val f = IntArray(86)
        f[24] = 41
        f[26] = ((now - FORTNIGHT_EPOCH) / (1000L * 60 * 60 * 24 * 14)).toInt() and 0xFF
        f[27] = 6
        f[28] = 3
        f[35] = 1
        f[38] = 0x21
        f[66] = 3
        val infoLen = jsBytes(BROWSER_INFO).size
        f[79] = infoLen and 0xFF
        f[80] = (infoLen shr 8) and 0xFF
        val tailLen = jsBytes("${(now + 3) and 0xFF},").size
        f[84] = tailLen and 0xFF
        f[85] = (tailLen shr 8) and 0xFF

        fun le(first: Int, v: Long, n: Int) {
            for (i in 0 until n) f[first + i] = ((v shr (8 * i)) and 0xFF).toInt()
        }
        le(29, now, 6)
        le(44, 14L, 4)
        le(40, 0L, 4)
        le(60, now - 1, 6)
        le(67, PAGE_ID, 4)
        le(71, AID, 4)

        fun chain(d: IntArray, s0: Int, s1: Int, s2: Int, i0: Int, i1: Int, offset: Int, sentinel: Int, fallback: Int) {
            f[s0] = d[i0]
            f[s1] = d[i1]
            f[s2] = (offset until d.size).map { d[it] }.firstOrNull { it != sentinel } ?: fallback
        }
        chain(qd, 48, 49, 51, 9, 18, 3, 11, 12)
        chain(bd, 52, 53, 55, 10, 19, 4, 8, 9)
        chain(ud, 56, 57, 59, 11, 21, 5, 12, 13)
        return f
    }

    private fun digestTwice(text: String): IntArray {
        val first = sm3((text + SALT).toByteArray(Charsets.UTF_8))
        return sm3(ByteArray(first.size) { first[it].toByte() })
    }

    /** 按 UTF-16 单元转字节：小于 0x100 占一个字节，否则大端两个字节 */
    private fun jsBytes(s: String): List<Int> {
        val out = ArrayList<Int>(s.length)
        for (c in s) {
            if (c.code and 0xFF00 != 0) out += c.code shr 8
            out += c.code and 0xFF
        }
        return out
    }

    private fun maskPair(a: Int, b: Int, low: Int, high: Int, rand: (Int) -> Int): List<Int> {
        val noise = rand(65535)
        val l = if (low < 0) noise and 0xFF else low and 0xFF
        val h = if (high < 0) (noise shr 8) and 0xFF else high and 0xFF
        return listOf(
            (l and 0xAA) or (a and 0x55), (l and 0x55) or (a and 0xAA),
            (h and 0xAA) or (b and 0x55), (h and 0x55) or (b and 0xAA),
        )
    }

    /** 每 3 个数据字节加 1 个噪声字节，扩成 4 个 */
    private fun expandNoise(body: List<Int>, rand: (Int) -> Int): List<Int> {
        val out = ArrayList<Int>()
        var off = 0
        while (off < body.size) {
            val g = body.subList(off, minOf(off + 3, body.size))
            off += 3
            if (g.size < 3) {
                out += g[0]
                if (g.size > 1 && g[1] != 0) out += g[1]
                continue
            }
            val noise = rand(1000) and 0xFF
            for (i in 0 until 3) out += (noise and noiseMasks[i]) or (g[i] and dataMasks[i])
            out += (g[0] and noiseMasks[0]) or (g[1] and noiseMasks[1]) or (g[2] and noiseMasks[2])
        }
        return out
    }

    /** SDK 变体 RC4：S 盒倒序初始化，密钥调度带乘法 */
    private fun rc4(key: IntArray, data: IntArray): IntArray {
        val box = IntArray(256) { 255 - it }
        fun swap(x: Int, y: Int) {
            val t = box[x]
            box[x] = box[y]
            box[y] = t
        }
        var j = 0
        for (i in 0 until 256) {
            j = (j * box[i] + j + key[i % key.size]) % 256
            swap(i, j)
        }
        var i = 0
        j = 0
        return IntArray(data.size) { n ->
            i = (i + 1) % 256
            j = (j + box[i]) % 256
            swap(i, j)
            data[n] xor box[(box[i] + box[j]) % 256]
        }
    }

    private fun b64(data: IntArray, alphabet: String): String {
        val out = StringBuilder()
        var off = 0
        while (off < data.size) {
            val len = minOf(3, data.size - off)
            var v = 0
            for (k in 0 until 3) v = (v shl 8) or (if (k < len) data[off + k] else 0)
            intArrayOf(18, 12, 6, 0).forEachIndexed { i, sh ->
                if (i <= len) out.append(alphabet[(v shr sh) and 0x3F])
            }
            off += 3
        }
        while (out.length % 4 != 0) out.append('=')
        return out.toString()
    }

    /** SM3（GB/T 32905-2016），返回 32 个 0..255 的值 */
    private fun sm3(msg: ByteArray): IntArray {
        val state = intArrayOf(
            0x7380166F, 0x4914B2B9, 0x172442D7, 0xDA8A0600.toInt(),
            0xA96F30BC.toInt(), 0x163138AA, 0xE38DEE4D.toInt(), 0xB0FB0E4E.toInt(),
        )
        val total = (msg.size + 9 + 63) / 64 * 64
        val padded = msg.copyOf(total)
        padded[msg.size] = 0x80.toByte()
        val bitLen = msg.size.toLong() * 8
        for (i in 0 until 8) padded[total - 1 - i] = (bitLen shr (8 * i)).toByte()

        fun p1(x: Int) = x xor x.rotateLeft(15) xor x.rotateLeft(23)
        for (off in 0 until total step 64) {
            val w = IntArray(68)
            for (i in 0 until 16) {
                var v = 0
                for (k in 0 until 4) v = (v shl 8) or (padded[off + 4 * i + k].toInt() and 0xFF)
                w[i] = v
            }
            for (j in 16 until 68) {
                w[j] = p1(w[j - 16] xor w[j - 9] xor w[j - 3].rotateLeft(15)) xor w[j - 13].rotateLeft(7) xor w[j - 6]
            }
            var a = state[0]; var b = state[1]; var c = state[2]; var d = state[3]
            var e = state[4]; var f = state[5]; var g = state[6]; var h = state[7]
            for (j in 0 until 64) {
                val t = if (j < 16) 0x79CC4519 else 0x7A879D8A
                val ff = if (j < 16) a xor b xor c else (a and b) or (a and c) or (b and c)
                val gg = if (j < 16) e xor f xor g else (e and f) or (e.inv() and g)
                val ss1 = (a.rotateLeft(12) + e + t.rotateLeft(j)).rotateLeft(7)
                val ss2 = ss1 xor a.rotateLeft(12)
                val tt1 = ff + d + ss2 + (w[j] xor w[j + 4])
                val tt2 = gg + h + ss1 + w[j]
                d = c; c = b.rotateLeft(9); b = a; a = tt1
                h = g; g = f.rotateLeft(19); f = e
                e = tt2 xor tt2.rotateLeft(9) xor tt2.rotateLeft(17)
            }
            val round = intArrayOf(a, b, c, d, e, f, g, h)
            for (i in 0 until 8) state[i] = state[i] xor round[i]
        }
        return IntArray(32) { (state[it / 4] ushr (24 - 8 * (it % 4))) and 0xFF }
    }
}
