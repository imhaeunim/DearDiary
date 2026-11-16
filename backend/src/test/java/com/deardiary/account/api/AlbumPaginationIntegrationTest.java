package com.deardiary.account.api;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import java.util.List;
import java.util.UUID;
import com.deardiary.auth.application.SignUpService;
import com.deardiary.auth.domain.SignUpCommand;
import com.deardiary.message.application.MessageService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@ActiveProfiles("local")
@TestPropertySource(properties = {"PHONE_HMAC_KEY=AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=", "PHONE_ENCRYPTION_KEY=AQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQE="})
class AlbumPaginationIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired SignUpService signUp;
    @Autowired MessageService messages;
    @Autowired JdbcClient jdbc;
    private UsernamePasswordAuthenticationToken user(UUID id) { return UsernamePasswordAuthenticationToken.authenticated(id, null, List.of(new SimpleGrantedAuthority("ROLE_USER"))); }

    @Test void selectionOrderingPrivacyAndPagination() throws Exception {
        var sender = signUp.signUp(new SignUpCommand("pagesender", "password123", "보낸이", "01077778881"));
        var owner = signUp.signUp(new SignUpCommand("pageowner", "password123", "받는이", "01077778882"));
        var stranger = signUp.signUp(new SignUpCommand("pageother", "password123", "타인", "01077778883"));
        jdbc.sql("UPDATE app.users SET public_id='page.owner' WHERE id=:id").param("id",owner.id()).update();
        var ids = new java.util.ArrayList<UUID>();
        for (int i=0; i<22; i++) ids.add(messages.send(sender.id(), null, "page.owner", "메시지 " + i, true, "친구", "key-" + i).message().id());
        for (int i=0; i<21; i++) mvc.perform(put("/api/messages/"+ids.get(i)+"/album").with(authentication(user(owner.id()))).with(csrf())
            .contentType(MediaType.APPLICATION_JSON).content("{\"showSenderName\":false}")).andExpect(status().isOk());
        mvc.perform(put("/api/messages/"+ids.get(21)+"/album/order").with(authentication(user(owner.id()))).with(csrf())
            .contentType(MediaType.APPLICATION_JSON).content("{\"position\":1}")).andExpect(status().isNotFound());
        mvc.perform(put("/api/messages/"+ids.get(20)+"/album/order").with(authentication(user(stranger.id()))).with(csrf())
            .contentType(MediaType.APPLICATION_JSON).content("{\"position\":1}")).andExpect(status().isNotFound());
        mvc.perform(put("/api/messages/"+ids.get(20)+"/album/order").with(authentication(user(owner.id()))).with(csrf())
            .contentType(MediaType.APPLICATION_JSON).content("{\"position\":1}")).andExpect(status().isOk());
        String first = mvc.perform(get("/api/profiles/page.owner/album")).andExpect(status().isOk())
            .andExpect(jsonPath("$.items.length()").value(20)).andExpect(jsonPath("$.items[0].id").value(ids.get(20).toString()))
            .andExpect(jsonPath("$.items[0].senderDisplayName").doesNotExist()).andReturn().getResponse().getContentAsString();
        String cursor = com.jayway.jsonpath.JsonPath.read(first, "$.nextCursor");
        mvc.perform(get("/api/profiles/page.owner/album").param("cursor",cursor)).andExpect(status().isOk())
            .andExpect(jsonPath("$.items.length()").value(1)).andExpect(jsonPath("$.items[0].id").value(ids.get(19).toString()))
            .andExpect(jsonPath("$.nextCursor").doesNotExist());
        mvc.perform(get("/api/profiles/page.owner/album").param("cursor","bad")).andExpect(status().isBadRequest());
        mvc.perform(put("/api/messages/"+ids.get(20)+"/album").with(authentication(user(owner.id()))).with(csrf())
            .contentType(MediaType.APPLICATION_JSON).content("{\"showSenderName\":true}")).andExpect(status().isOk());
        mvc.perform(get("/api/profiles/page.owner/album")).andExpect(jsonPath("$.items[0].senderDisplayName").doesNotExist());
        mvc.perform(get("/api/messages/inbox").with(authentication(user(owner.id())))).andExpect(jsonPath("$.items.length()").value(20)).andExpect(jsonPath("$.nextCursor").isNotEmpty());
        mvc.perform(get("/api/messages/sent").with(authentication(user(sender.id())))).andExpect(jsonPath("$.items.length()").value(20)).andExpect(jsonPath("$.nextCursor").isNotEmpty());
        mvc.perform(post("/api/messages/"+ids.get(0)+"/replies").with(authentication(user(owner.id()))).with(csrf())
            .contentType(MediaType.APPLICATION_JSON).content("{\"body\":\"hi\",\"anonymous\":true}")).andExpect(status().isNotFound());
    }
}
