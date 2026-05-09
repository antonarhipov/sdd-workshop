package org.example.sdd.web;

import org.example.sdd.repository.TemperatureReadingRepository;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class PageController {

    private final TemperatureReadingRepository repository;

    public PageController(TemperatureReadingRepository repository) {
        this.repository = repository;
    }

    @GetMapping("/")
    public String index(Model model) {
        model.addAttribute("sensors", repository.findDistinctSensorNames());
        return "index";
    }
}
