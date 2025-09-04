package ai.candidly.web;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
public class RootController {
    @GetMapping("/")
    public Map<String, Object> hello() {
        return Map.of("service", "candidly-java-api", "status", "ok");
    }
}
