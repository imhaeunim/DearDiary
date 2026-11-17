package com.deardiary.message.image;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.util.List;
import java.util.UUID;
import javax.imageio.ImageIO;
import com.deardiary.auth.application.SignUpService;
import com.deardiary.auth.domain.SignUpCommand;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
@Transactional
class ImageMessageIntegrationTest {
	@Autowired MockMvc mvc;
	@Autowired SignUpService signUp;
	@Autowired JdbcClient jdbc;
	@MockitoBean R2Storage storage;

	@Test
	void imageLimitPrivateAccessRetryAndAlbumVisibility() throws Exception {
		String suffix = UUID.randomUUID().toString().replace("-", "").substring(0,8);
		String publicId = "image." + suffix;
		var sender = signUp.signUp(new SignUpCommand("from" + suffix, "password123", "보낸사람", null));
		var receiver = signUp.signUp(new SignUpCommand("to" + suffix, "password123", "받는사람", null));
		var stranger = signUp.signUp(new SignUpCommand("other" + suffix, "password123", "다른사람", null));
		jdbc.sql("UPDATE app.users SET public_id=:publicId WHERE id=:id").param("publicId",publicId).param("id",receiver.id()).update();
		var output = new ByteArrayOutputStream();
		ImageIO.write(new BufferedImage(10,10,BufferedImage.TYPE_INT_RGB),"jpeg",output);
		byte[] photo = output.toByteArray();
		when(storage.key(anyStringUuid())).thenAnswer(inv -> "letter/" + inv.getArgument(0));
		when(storage.get(anyString())).thenReturn(photo);
		String messageId = null;
		for (int i=0;i<5;i++) {
			var response = mvc.perform(multipart("/api/messages").file(new MockMultipartFile("image","photo.jpg","image/jpeg",photo))
				.param("recipientPublicId",publicId).param("body","hello").param("anonymous","true").param("senderName","친구")
				.header("Idempotency-Key","photo-"+i).with(authentication(user(sender.id()))).with(csrf()))
				.andExpect(status().isCreated()).andExpect(jsonPath("$.imageUrl").isNotEmpty()).andReturn().getResponse().getContentAsString();
			if (i==0) messageId = com.jayway.jsonpath.JsonPath.read(response,"$.id");
		}
		mvc.perform(multipart("/api/messages").file(new MockMultipartFile("image","photo.jpg","image/jpeg",photo))
			.param("recipientPublicId",publicId).param("body","hello").param("anonymous","true").param("senderName","친구")
			.header("Idempotency-Key","photo-0").with(authentication(user(sender.id()))).with(csrf())).andExpect(status().isOk());
		mvc.perform(get("/api/messages/"+messageId+"/image").with(authentication(user(stranger.id())))).andExpect(status().isNotFound());
		mvc.perform(get("/api/messages/"+messageId+"/image").with(authentication(user(receiver.id())))).andExpect(status().isOk());
		mvc.perform(get("/api/messages/inbox").with(authentication(user(receiver.id())))).andExpect(status().isOk()).andExpect(jsonPath("$.items[0].imageUrl").isNotEmpty());
		mvc.perform(put("/api/messages/"+messageId+"/album").with(authentication(user(stranger.id()))).with(csrf())
			.contentType(MediaType.APPLICATION_JSON).content("{\"showSenderName\":true}")).andExpect(status().isNotFound());
		mvc.perform(put("/api/messages/"+messageId+"/album").with(authentication(user(receiver.id()))).with(csrf())
			.contentType(MediaType.APPLICATION_JSON).content("{\"showSenderName\":false}")).andExpect(status().isOk());
		mvc.perform(get("/api/profiles/"+publicId+"/album")).andExpect(status().isOk())
			.andExpect(jsonPath("$.items[0].senderDisplayName").doesNotExist()).andExpect(jsonPath("$.items[0].imageUrl").isNotEmpty());
		mvc.perform(put("/api/messages/"+messageId+"/album").with(authentication(user(receiver.id()))).with(csrf())
			.contentType(MediaType.APPLICATION_JSON).content("{\"showSenderName\":true}")).andExpect(status().isOk());
		mvc.perform(get("/api/profiles/"+publicId+"/album")).andExpect(status().isOk())
			.andExpect(jsonPath("$.items[0].senderDisplayName").doesNotExist());
		mvc.perform(delete("/api/messages/"+messageId+"/album").with(authentication(user(receiver.id()))).with(csrf())).andExpect(status().isNoContent());
		mvc.perform(get("/api/profiles/"+publicId+"/album/"+messageId+"/image")).andExpect(status().isNotFound());
		mvc.perform(multipart("/api/messages").file(new MockMultipartFile("image","photo.jpg","image/jpeg",photo))
			.param("recipientPublicId",publicId).param("body","hello").param("anonymous","true").param("senderName","친구")
			.header("Idempotency-Key","photo-6").with(authentication(user(sender.id()))).with(csrf())).andExpect(status().isTooManyRequests());
	}
	private UUID anyStringUuid() { return org.mockito.ArgumentMatchers.any(UUID.class); }
	private UsernamePasswordAuthenticationToken user(UUID id) {
		return UsernamePasswordAuthenticationToken.authenticated(id,null,List.of(new SimpleGrantedAuthority("ROLE_USER")));
	}
}
