package com.demo.coffee;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/coffee")
public class CoffeeController {

    private final ChatClient chatClient;
    private final CoffeeOrderRepository repo;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public CoffeeController(ChatClient.Builder builder, CoffeeOrderRepository repo) {
        this.chatClient = builder.build();
        this.repo = repo;
    }

    // CREATE + AI BREW: generate a compact recipe and save it with the chosen nickname.
    @GetMapping
    public CoffeeOrder recommend(
            @RequestParam(defaultValue = "Coffee friend") String nickname,
            @RequestParam(defaultValue = "sleepy") String mood,
            @RequestParam(defaultValue = "any") String temperature) throws JsonProcessingException {

        BrewCard brewCard = chatClient.prompt()
                .system("""
                        You are Coffee Barista, a witty, warm Coimbatore barista.
                        Create a short, distinctive coffee recipe suited to the customer's mood
                        and hot, cold, or surprise-me preference. Use one playful Coimbatore
                        reference in the quote. Return exactly three short ingredients and
                        exactly three concise preparation steps. Keep every field brief.
                        """)
                .user("""
                        Barista nickname: %s
                        Customer mood: %s
                        Coffee preference: %s
                        """.formatted(nickname, mood, temperature))
                .call()
                .entity(BrewCard.class);

        if (brewCard == null) {
            throw new IllegalStateException("The AI barista returned an empty recipe.");
        }

        String recommendation = objectMapper.writeValueAsString(brewCard);
        return repo.save(new CoffeeOrder(nickname, mood, temperature, recommendation));
    }

    // READ ALL: fetch saved brews from MySQL.
    @GetMapping("/orders")
    public List<CoffeeOrder> getAllOrders() {
        return repo.findAll();
    }

    // 3. READ ONE: Fetch a single brew by ID (GET /coffee/orders/{id})
    @GetMapping("/orders/{id}")
    public ResponseEntity<CoffeeOrder> getOrderById(@PathVariable Long id) {
        return repo.findById(id)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    // 4. UPDATE: Edit mood/temperature of an existing brew (PUT
    // /coffee/orders/{id})
    @PutMapping("/orders/{id}")
    public ResponseEntity<CoffeeOrder> updateOrder(@PathVariable Long id, @RequestBody CoffeeOrder updated) {
        return repo.findById(id).map(existing -> {
            existing.setNickname(updated.getNickname());
            existing.setMood(updated.getMood());
            existing.setTemperature(updated.getTemperature());
            return ResponseEntity.ok(repo.save(existing));
        }).orElse(ResponseEntity.notFound().build());
    }

    // 5. DELETE: Delete a saved brew by ID (DELETE /coffee/orders/{id})
    @DeleteMapping("/orders/{id}")
    public ResponseEntity<Void> deleteOrder(@PathVariable Long id) {
        if (!repo.existsById(id)) {
            return ResponseEntity.notFound().build();
        }
        repo.deleteById(id);
        return ResponseEntity.noContent().build();
    }

    public record BrewCard(String coffeeName, String quote, List<String> ingredients, List<String> steps) {
    }
}