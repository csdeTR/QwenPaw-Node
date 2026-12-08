package io.qwenpaw.node.ui.agents

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AgentEditDraftTest {

    private val json = Json { ignoreUnknownKeys = true }

    private fun raw(text: String) = json.parseToJsonElement(text).jsonObject

    @Test
    fun `draft reads pure description and mail from raw config`() {
        val draft = agentDraftFromRaw(
            raw(
                """
                {
                  "id":"test","name":"test","description":"测试智能体",
                  "workspace_dir":"/home/csdetr/.qwenpaw/workspaces/test",
                  "backend":"qwenpaw","skill_names":["docx"],
                  "mail":{"is_new_account":false,
                    "credential":{"name":"me","domain":"163.com","provider":""},
                    "push":{"mode":"rules_only","poll_interval_seconds":90,
                      "access_control_enabled":true}},
                  "unknown_field":{"keep":true}
                }
                """,
            ),
        )
        assertEquals("测试智能体", draft.description)
        assertEquals("/home/csdetr/.qwenpaw/workspaces/test", draft.workspaceDir)
        assertEquals(AgentMailMode.PERSONAL, draft.mailMode)
        assertEquals("me", draft.mailAccount)
        assertEquals("163.com", draft.mailDomain)
        assertEquals("rules_only", draft.mailPushMode.wire)
        assertEquals(90, draft.mailPollSeconds)
        assertTrue(draft.mailAccessControl)
        assertEquals(setOf("docx"), draft.selectedSkills)
        assertEquals("", draft.id)
    }

    @Test
    fun `name only update preserves mail skills and unknown fields`() {
        val original = raw(
            """
            {"id":"test","name":"old","description":"old","backend":"qwenpaw",
             "workspace_dir":"/w","skill_names":["docx"],
             "mail":{"is_new_account":false,
               "credential":{"name":"me","domain":"163.com","provider":""},
               "push":{"mode":"off","poll_interval_seconds":60,
                 "access_control_enabled":false,"rules":[{"field":"from","contains":"a"}]}},
             "unknown_field":{"keep":true}}
            """,
        )
        val draft = agentDraftFromRaw(original).copy(name = "new", description = "new desc")
        val body = buildAgentUpdateBody(original, draft, AgentEditTouched())
        assertEquals("new", body["name"]?.jsonPrimitive?.content)
        assertEquals("new desc", body["description"]?.jsonPrimitive?.content)
        assertEquals("qwenpaw", body["backend"]?.jsonPrimitive?.content)
        assertEquals("docx", body["skill_names"]?.jsonArray?.first()?.jsonPrimitive?.content)
        assertTrue(body.containsKey("unknown_field"))
        val push = body["mail"]?.jsonObject?.get("push")?.jsonObject
        assertEquals(1, push?.get("rules")?.jsonArray?.size)
    }

    @Test
    fun `mail update keeps rules and omits blank auth code`() {
        val original = raw(
            """
            {"id":"test","name":"old","description":"old","backend":"qwenpaw",
             "mail":{"is_new_account":false,
               "credential":{"name":"me","domain":"163.com","provider":""},
               "push":{"mode":"off","poll_interval_seconds":60,
                 "access_control_enabled":false,"rules":[{"field":"from","contains":"a"}]}}}
            """,
        )
        val draft = agentDraftFromRaw(original).copy(mailPushMode = MailPushMode.AGENT_ALL)
        val body = buildAgentUpdateBody(
            original,
            draft,
            AgentEditTouched(mail = true),
        )
        val mail = body["mail"]?.jsonObject
        val credential = mail?.get("credential")?.jsonObject
        assertFalse(credential?.containsKey("auth_code") == true)
        assertEquals("agent_all", mail?.get("push")?.jsonObject?.get("mode")?.jsonPrimitive?.content)
        assertEquals(1, mail?.get("push")?.jsonObject?.get("rules")?.jsonArray?.size)
    }

    @Test
    fun `switching to third party clears mail and skills`() {
        val original = raw(
            """
            {"id":"test","name":"old","description":"old","backend":"qwenpaw",
             "mail":{"is_new_account":false,"credential":{"name":"me","domain":"163.com"}},
             "skill_names":["docx"]}
            """,
        )
        val draft = agentDraftFromRaw(original).copy(backend = "qoder")
        val body = buildAgentUpdateBody(
            original,
            draft,
            AgentEditTouched(backend = true),
        )
        assertEquals("qoder", body["backend"]?.jsonPrimitive?.content)
        assertEquals(JsonNull, body["mail"])
        assertEquals(JsonNull, body["skill_names"])
    }

    @Test
    fun `skills update writes selected names`() {
        val original = raw(
            """{"id":"test","name":"old","description":"old","backend":"qwenpaw"}""",
        )
        val draft = agentDraftFromRaw(original).copy(selectedSkills = setOf("docx", "mailbox"))
        val body = buildAgentUpdateBody(original, draft, AgentEditTouched(skills = true))
        assertEquals(
            listOf("docx", "mailbox"),
            body["skill_names"]?.jsonArray?.map { it.jsonPrimitive.content },
        )
    }

    @Test
    fun `mail identity changes keep validation strict`() {
        val raw = raw(
            """
            {"id":"test","name":"old","description":"old","backend":"qwenpaw",
             "mail":{"is_new_account":false,"credential":{"name":"me","domain":"163.com"}}}
            """,
        )
        val state = AgentCreateUiState(
            draft = agentDraftFromRaw(raw),
            editingAgentId = "test",
            editMailOriginal = agentMailIdentity(raw),
        )
        assertTrue(state.validation.canSave)
        val changed = state.copy(
            draft = state.draft.copy(mailAccount = "other"),
        )
        assertFalse(changed.validation.canSave)
    }
}