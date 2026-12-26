package com.emptypaper;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.util.Base64;
import java.util.UUID;
import java.security.SecureRandom;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class MarketIntegrationTest {
    private static PostgreSQLContainer<?> postgres;
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        String url = System.getenv("EP_DISPOSABLE_TEST_JDBC_URL");
        if (url == null) {
            postgres = new PostgreSQLContainer<>("postgres:16");
            postgres.start();
            registry.add("spring.datasource.url", postgres::getJdbcUrl);
            registry.add("spring.datasource.username", postgres::getUsername);
            registry.add("spring.datasource.password", postgres::getPassword);
        } else {
            registry.add("spring.datasource.url", () -> url);
        }
        byte[] secret = new byte[32];
        new SecureRandom().nextBytes(secret);
        registry.add("app.jwt.secret", () -> Base64.getEncoder().encodeToString(secret));
    }

    @AfterAll
    static void stopContainer() {
        if (postgres != null) postgres.stop();
    }

    private JsonNode account() throws Exception {
        String body = """
            {"email":"%s@example.test","password":"password-example","displayName":"Sam","role":"ADMIN"}
            """.formatted(UUID.randomUUID());
        mvc.perform(post("/api/auth/register").contentType("application/json").content(body))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.role").value("USER"))
                .andExpect(jsonPath("$.passwordHash").doesNotExist());
        mvc.perform(post("/api/auth/register").contentType("application/json").content(body))
                .andExpect(status().isConflict());
        String response = mvc.perform(post("/api/auth/login").contentType("application/json").content(body))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return mapper.readTree(response);
    }

    @Autowired org.springframework.jdbc.core.simple.JdbcClient db;

    private String adminToken() throws Exception {
        JsonNode user = account().path("user");
        db.sql("UPDATE app_user SET role='ADMIN' WHERE id=?").param(user.path("id").asLong()).update();
        String login = mapper.writeValueAsString(java.util.Map.of("email",user.path("email").asText(),
                "password","password-example"));
        var result = mvc.perform(post("/api/auth/login").contentType("application/json").content(login))
                .andExpect(status().isOk()).andReturn();
        return "Bearer "+mapper.readTree(result.getResponse().getContentAsString()).path("token").asText();
    }

    @Test
    void managesCategoriesWithoutRemovingRecords() throws Exception {
        String root = "/api/admin/categories";
        String admin = adminToken();
        String normal = "Bearer "+account().get("token").asText();
        String name = "Music-"+UUID.randomUUID();
        String body = mapper.writeValueAsString(java.util.Map.of("name",name));
        mvc.perform(get(root)).andExpect(status().isUnauthorized());
        mvc.perform(post(root).header("Authorization",normal).contentType("application/json").content(body))
                .andExpect(status().isForbidden());
        var result = mvc.perform(post(root).header("Authorization",admin).contentType("application/json").content(body))
                .andExpect(status().isCreated()).andReturn();
        JsonNode category = mapper.readTree(result.getResponse().getContentAsString());
        String path = root+"/"+category.get("id");
        mvc.perform(post(root).header("Authorization",admin).contentType("application/json").content(body.replace("Music","music")))
                .andExpect(status().isConflict());
        mvc.perform(put(path).header("Authorization",admin).contentType("application/json").content(body.replace("Music","Instruments")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.slug").value(category.get("slug").asText()));
        String match = "$[?(@.id == "+category.get("id")+")]";
        mvc.perform(patch(path+"?active=false").header("Authorization",admin)).andExpect(status().isNoContent());
        mvc.perform(get("/api/categories")).andExpect(jsonPath(match).isEmpty());
        mvc.perform(get(root).header("Authorization",admin)).andExpect(jsonPath(match).isNotEmpty());
        mvc.perform(patch(path+"?active=true").header("Authorization",admin)).andExpect(status().isNoContent());
        mvc.perform(get("/api/categories")).andExpect(jsonPath(match).isNotEmpty());
    }

    @Test
    void authAndPublicRoutes() throws Exception {
        mvc.perform(get("/api/hello")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/categories")).andExpect(status().isOk()).andExpect(jsonPath("$[0].id").exists());
        mvc.perform(get("/api/me").header("Authorization", "Bearer "+account().get("token").asText()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.displayName").value("Sam"));
        mvc.perform(get("/v3/api-docs")).andExpect(status().isOk()).andExpect(jsonPath("$.paths").exists());
    }

    @Test
    void listingOwnershipAndPrivateMessages() throws Exception {
        String seller = "Bearer "+account().get("token").asText();
        JsonNode user = account();
        String buyer = "Bearer "+user.get("token").asText();
        String stranger = "Bearer "+account().get("token").asText();
        var json = new MockMultipartFile("item", "item.json", "application/json", """
            {"title":"Desk","categoryId":2,"price":49.99,"condition":"GOOD","suburb":"Darwin",
             "state":"NT","postcode":"0800","description":"Solid wood"}
            """.getBytes());
        var invalid = new MockMultipartFile("photos", "x.jpg", "image/jpeg", new byte[]{1,2,3});
        mvc.perform(multipart("/api/items").file(json).file(invalid).header("Authorization",seller))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/me/items").header("Authorization",seller)).andExpect(jsonPath("$.length()").value(0));
        var bytes = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(5, 5, BufferedImage.TYPE_INT_RGB), "png", bytes);
        var photo = new MockMultipartFile("photos","desk.png","image/png",bytes.toByteArray());
        String result = mvc.perform(multipart("/api/items").file(json).file(photo).header("Authorization",seller))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.postcode").value("0800"))
                .andReturn().getResponse().getContentAsString();
        JsonNode item = mapper.readTree(result);
        mvc.perform(patch("/api/admin/categories/2?active=false").header("Authorization",adminToken()))
                .andExpect(status().isConflict());
        String path = "/api/items/"+item.get("id");
        String editPath = path+"?revision=0";
        String changes = """
            {"title":"Oak desk","description":"Excellent","categoryId":2,"price":35.50,
             "condition":"LIKE_NEW","suburb":"Glebe","state":"NSW","postcode":"2037"}
            """;
        mvc.perform(put(editPath).header("Authorization",buyer).contentType("application/json").content(changes))
                .andExpect(status().isNotFound());
        mvc.perform(put(editPath).header("Authorization",seller).contentType("application/json")
                .content(changes.replace("35.50","-1"))).andExpect(status().isBadRequest());
        mvc.perform(put(editPath).header("Authorization",seller).contentType("application/json").content(changes))
                .andExpect(status().isOk()).andExpect(jsonPath("$.revision").value(1))
                .andExpect(jsonPath("$.price").value(35.5)).andExpect(jsonPath("$.title").value("Oak desk"))
                .andExpect(jsonPath("$.photos").value(item.get("photos").asText()));
        mvc.perform(put(editPath).header("Authorization",seller).contentType("application/json").content(changes))
                .andExpect(status().isConflict());
        String thread = "/api/inbox/"+item.get("id")+"/"+user.path("user").get("id");
        mvc.perform(get("/api/photos/"+item.get("photos").asText())).andExpect(status().isOk());
        mvc.perform(post(thread).header("Authorization",buyer).contentType("application/json").content("{\"body\":\"Hi\"}"))
                .andExpect(status().isCreated());
        mvc.perform(get(thread).header("Authorization",stranger)).andExpect(jsonPath("$.length()").value(0));
        mvc.perform(get(thread).header("Authorization",seller)).andExpect(jsonPath("$[0].body").value("Hi"));
        mvc.perform(patch(path+"/status?status=SOLD").header("Authorization",buyer)).andExpect(status().isNotFound());
        mvc.perform(patch(path+"/status?status=REMOVED").header("Authorization",seller)).andExpect(status().isNoContent());
        mvc.perform(get(path)).andExpect(status().isNotFound());
        mvc.perform(get("/api/photos/"+item.get("photos").asText())).andExpect(status().isNotFound());
    }
}
