package ru.reviewparser.controller;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import ru.reviewparser.dto.ParseRequest;
import ru.reviewparser.dto.ParseResponse;
import ru.reviewparser.service.ParseService;

@RestController
@RequestMapping("/api")
public class ParseController {

    private final ParseService parseService;

    public ParseController(ParseService parseService) {
        this.parseService = parseService;
    }

    /** Поставить книгу в очередь на парсинг. */
    @PostMapping("/parse")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public ParseResponse parse(@RequestBody ParseRequest request) {
        return parseService.submit(request.url());
    }
}
