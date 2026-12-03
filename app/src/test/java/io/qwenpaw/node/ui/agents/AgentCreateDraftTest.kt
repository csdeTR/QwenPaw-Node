package io.qwenpaw.node.ui.agents

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AgentCreateDraftTest {

    private val validMail = AgentCreateDraft(
        name = "Mail",
        mailMode = AgentMailMode.PERSONAL,
        mailAccount = "bot",
        mailDomain = "163.com",
        mailAuthCode = "1234567890abcdef",
    )

    @Test
    fun minimalDraftOnlyRequiresName() {
        val draft = AgentCreateDraft(name = "Alpha")
        assertTrue(draft.validate().canSave)
        val dto = draft.toRequestDto()
        assertEquals("Alpha", dto.name)
        assertNull(dto.id)
        assertNull(dto.workspaceDir)
        assertNull(dto.mail)
        assertEquals(AgentCreateDraft.QWENPAW_BACKEND, dto.backend ?: AgentCreateDraft.QWENPAW_BACKEND)
    }

    @Test
    fun blankNameIsRejected() {
        val draft = AgentCreateDraft(name = "   ")
        assertFalse(draft.validate().canSave)
        assertEquals(AgentNameError.MISSING, draft.validate().nameError)
    }

    @Test
    fun idRulesMatchServer() {
        assertNull(AgentCreateDraft.validateAgentId(""))
        assertEquals(AgentIdError.LENGTH, AgentCreateDraft.validateAgentId("a"))
        assertNull(AgentCreateDraft.validateAgentId("agent_1"))
        assertNull(AgentCreateDraft.validateAgentId("A-1"))
        assertEquals(AgentIdError.RESERVED, AgentCreateDraft.validateAgentId("default"))
        assertEquals(AgentIdError.CHARACTERS, AgentCreateDraft.validateAgentId("-bad"))
        assertEquals(AgentIdError.CHARACTERS, AgentCreateDraft.validateAgentId("bad-"))
        assertEquals(AgentIdError.CHARACTERS, AgentCreateDraft.validateAgentId("has space"))
        assertEquals(AgentIdError.LENGTH, AgentCreateDraft.validateAgentId("a".repeat(65)))
    }

    @Test
    fun personalMailUsesKnownDomainWithoutProvider() {
        val dto = validMail.toRequestDto()
        val mail = dto.mail ?: error("mail missing")
        assertFalse(mail.isNewAccount)
        assertEquals("", mail.credential.provider)
        assertEquals(16, mail.credential.authCode.length)
        assertEquals("off", mail.push?.mode)
    }

    @Test
    fun dedicatedMailSetsNewAccount() {
        val dto = validMail.copy(mailMode = AgentMailMode.DEDICATED).toRequestDto()
        assertTrue(dto.mail?.isNewAccount == true)
    }

    @Test
    fun customDomainRequiresProvider() {
        val without = validMail.copy(mailDomain = "corp.example")
        assertEquals(AgentMailError.PROVIDER_MISSING, without.validate().mailError)
        val with = without.copy(mailProvider = "tencent_exmail")
        assertNull(with.validate().mailError)
        assertEquals("tencent_exmail", with.toRequestDto().mail?.credential?.provider)
    }

    @Test
    fun authCodeMustBeExactlySixteenCharacters() {
        assertEquals(
            AgentMailError.AUTH_CODE_LENGTH,
            validMail.copy(mailAuthCode = "short").validate().mailError,
        )
        assertNull(validMail.copy(mailAuthCode = "a".repeat(16)).validate().mailError)
    }

    @Test
    fun missingMailAccountOrDomainIsRejected() {
        assertEquals(
            AgentMailError.ACCOUNT_MISSING,
            validMail.copy(mailAccount = " ").validate().mailError,
        )
        assertEquals(
            AgentMailError.DOMAIN_MISSING,
            validMail.copy(mailDomain = "").validate().mailError,
        )
    }

    @Test
    fun initialSkillsAllBuiltinAndNone() {
        val all = AgentCreateDraft(
            name = "A",
            initialSkills = InitialSkillChoice.ALL,
        ).toRequestDto(allSkillNames = listOf("x", "y"), builtinSkillNames = listOf("x"))
        assertEquals(listOf("x", "y"), all.skillNames)

        val builtin = AgentCreateDraft(
            name = "B",
            initialSkills = InitialSkillChoice.BUILTIN,
        ).toRequestDto(allSkillNames = listOf("x", "y"), builtinSkillNames = listOf("x"))
        assertEquals(listOf("x"), builtin.skillNames)

        val none = AgentCreateDraft(
            name = "C",
            initialSkills = InitialSkillChoice.NONE,
        ).toRequestDto(allSkillNames = listOf("x"), builtinSkillNames = listOf("x"))
        assertNull(none.skillNames)
    }

    @Test
    fun manualSkillSelectionOverridesPresetChoice() {
        val dto = AgentCreateDraft(
            name = "D",
            initialSkills = InitialSkillChoice.ALL,
            selectedSkills = setOf("b", "a"),
        ).toRequestDto(allSkillNames = listOf("a", "b", "c"), builtinSkillNames = listOf("a"))
        assertEquals(listOf("a", "b"), dto.skillNames)
    }

    @Test
    fun thirdPartyBackendOmitsMailAndSkills() {
        val dto = validMail.copy(
            backend = "qoder",
            backendSettings = mapOf("binary" to "/usr/bin/qoder", "empty" to ""),
        ).toRequestDto(allSkillNames = listOf("a"), builtinSkillNames = listOf("a"))
        assertEquals("qoder", dto.backend)
        assertNull(dto.mail)
        assertNull(dto.skillNames)
        assertEquals(mapOf("binary" to "/usr/bin/qoder"), dto.backendSettings)
    }

    @Test
    fun thirdPartyMailModeIsNotValidated() {
        // 第三方后端不显示邮箱；即便残留值也不应阻止保存或进入请求体。
        val draft = validMail.copy(backend = "qoder", mailAuthCode = "bad")
        assertTrue(draft.validate().canSave)
        assertNull(draft.toRequestDto().mail)
    }

    @Test
    fun qwenpawBackendIsOmittedFromPayload() {
        val dto = AgentCreateDraft(name = "Q").toRequestDto()
        assertNull(dto.backend)
    }

    @Test
    fun mailPushModeAndAccessControl() {
        val dto = validMail.copy(
            mailPushMode = MailPushMode.AGENT_ALL,
            mailAccessControl = true,
            mailPollSeconds = 0,
        ).toRequestDto()
        assertEquals("agent_all", dto.mail?.push?.mode)
        assertEquals(true, dto.mail?.push?.accessControlEnabled)
        assertEquals(1, dto.mail?.push?.pollIntervalSeconds)
    }

    @Test
    fun mailPushModeKeepsLegacyValues() {
        assertEquals(MailPushMode.RULES_ONLY, MailPushMode.fromWire("rules_only"))
        assertEquals(MailPushMode.RULES_THEN_AGENT, MailPushMode.fromWire("rules_then_agent"))
        assertEquals(MailPushMode.OFF, MailPushMode.fromWire("unknown"))
        val dto = validMail.copy(mailPushMode = MailPushMode.RULES_THEN_AGENT).toRequestDto()
        assertEquals("rules_then_agent", dto.mail?.push?.mode)
    }

    @Test
    fun draftWithImportFlagStillProducesPlainPayload() {
        val dto = validMail.copy(importAfterCreate = true).toRequestDto()
        assertNotNull(dto.mail)
        assertEquals("Mail", dto.name)
    }
}
