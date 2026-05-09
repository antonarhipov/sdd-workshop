package org.example.sdd.web;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api")
public class ReadingsApiController {

    private final ReadingsRepository repository;

    public ReadingsApiController(ReadingsRepository repository) {
        this.repository = repository;
    }

    @GetMapping("/sensors")
    public List<String> getSensors() {
        return repository.listSensors();
    }
}
