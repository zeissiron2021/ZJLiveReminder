package io.github.asoulschedule

import io.github.asoulschedule.data.LiveApi
import io.github.asoulschedule.data.ScheduleException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** LiveApi.parse 单测：样本取自 get_status_info_by_uids 的真实响应结构。 */
class LiveApiTest {

    @Test
    fun `parse maps known uids and skips unknown ones`() {
        val json = """
            {"code":0,"message":"success","data":{
              "672328094":{"uid":672328094,"room_id":22637261,"title":"【3D】谁是卧底","live_status":1,"online":309892,"live_time":1797681126},
              "3537115310721781":{"uid":3537115310721781,"room_id":30858592,"title":"【2D鸣潮】3.1主线！！","live_status":1,"online":224939,"live_time":1797666707},
              "672353429":{"uid":672353429,"room_id":22632424,"title":"【3D】和你好","live_status":2,"online":0,"live_time":0},
              "999":{"uid":999,"room_id":1,"title":"x","live_status":1,"online":0,"live_time":0}
            }}
        """.trimIndent()
        val map = LiveApi.parse(json)
        assertEquals(3, map.size) // 未知 uid 999 被跳过
        val diana = map["diana"]
        assertNotNull(diana)
        assertTrue(diana!!.isLive)
        assertEquals(22637261L, diana.roomId)
        assertEquals("【3D】谁是卧底", diana.title)
        val gladys = map["gladys"]
        assertNotNull(gladys)
        assertTrue(gladys!!.isLive)
        val bella = map["bella"]
        assertNotNull(bella)
        assertFalse(bella!!.isLive) // live_status=2 轮播不算推流
        assertNull(map["999"])
    }

    @Test(expected = ScheduleException::class)
    fun `parse throws on non-zero code`() {
        LiveApi.parse("""{"code":-400,"message":"bad request"}""")
    }

    @Test
    fun `parse tolerates missing data object`() {
        val map = LiveApi.parse("""{"code":0}""")
        assertTrue(map.isEmpty())
    }
}