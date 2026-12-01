package io.qwenpaw.node.avatar

import io.qwenpaw.node.ui.chat.UserAvatarSource
import io.qwenpaw.node.ui.chat.chooseAvatarFile
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 头像文件选择的回退规则：服务端缓存损坏时先回退本机图，再回退首字。
 */
class AvatarChooseFileTest {

    private val local = File("/tmp/local-user.img")
    private val server = File("/tmp/server-user.img")

    @Test
    fun `local source returns local file`() {
        assertEquals(
            local,
            chooseAvatarFile(UserAvatarSource.LOCAL, local, server, serverFailed = false),
        )
    }

    @Test
    fun `server source returns server file`() {
        assertEquals(
            server,
            chooseAvatarFile(UserAvatarSource.SERVER, local, server, serverFailed = false),
        )
    }

    @Test
    fun `failed server file falls back to local`() {
        assertEquals(
            local,
            chooseAvatarFile(UserAvatarSource.SERVER, local, server, serverFailed = true),
        )
    }

    @Test
    fun `failed server file without local ends at initial`() {
        assertNull(
            chooseAvatarFile(UserAvatarSource.SERVER, local = null, server = server, serverFailed = true),
        )
    }

    @Test
    fun `initial source has no file`() {
        assertNull(
            chooseAvatarFile(UserAvatarSource.INITIAL, local = null, server = null, serverFailed = false),
        )
    }
}
