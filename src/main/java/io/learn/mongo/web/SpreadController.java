package io.learn.mongo.web;

import io.learn.mongo.domain.Direction;
import io.learn.mongo.domain.SpreadDetail;
import io.learn.mongo.domain.SpreadDetailRepository;
import io.learn.mongo.domain.SpreadHeader;
import io.learn.mongo.domain.SpreadStatus;
import io.learn.mongo.outbox.OutboxEvent;
import io.learn.mongo.outbox.OutboxEventRepository;
import io.learn.mongo.service.SpreadSearchService;
import io.learn.mongo.service.SpreadService;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.NoSuchElementException;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class SpreadController {

    public record DetailInput(String currencyPair, Direction direction, BigDecimal spreadValue) {
    }

    public record CreateRequest(String name, String segment, String product, LocalDateTime effectiveTo,
                                List<DetailInput> details) {
    }

    private final SpreadService service;
    private final SpreadSearchService search;
    private final SpreadDetailRepository details;
    private final OutboxEventRepository outbox;

    public SpreadController(SpreadService service, SpreadSearchService search,
                            SpreadDetailRepository details, OutboxEventRepository outbox) {
        this.service = service;
        this.search = search;
        this.details = details;
        this.outbox = outbox;
    }

    @PostMapping("/headers")
    @ResponseStatus(HttpStatus.CREATED)
    public SpreadHeader create(@RequestBody CreateRequest req) {
        SpreadHeader header = new SpreadHeader(req.name(), req.segment(), req.product(), SpreadStatus.DRAFT, req.effectiveTo());
        List<SpreadDetail> rows = req.details() == null ? List.of() : req.details().stream()
                .map(d -> new SpreadDetail(null, d.currencyPair(), d.direction(), d.spreadValue()))
                .toList();
        return service.createDraft(header, rows);
    }

    @PostMapping("/headers/{id}/activate")
    public SpreadHeader activate(@PathVariable String id) {
        return service.activate(id);
    }

    @GetMapping("/headers")
    public Page<SpreadHeader> list(@RequestParam(required = false) SpreadStatus status,
                                   @RequestParam(required = false) String segment,
                                   @RequestParam(required = false) String product,
                                   @RequestParam(defaultValue = "0") int page,
                                   @RequestParam(defaultValue = "10") int size) {
        return search.search(status, segment, product, page, size);
    }

    @GetMapping("/headers/{id}/details")
    public List<SpreadDetail> details(@PathVariable String id) {
        return details.findByHeaderId(id);
    }

    @GetMapping("/outbox")
    public List<OutboxEvent> outbox() {
        return outbox.findAll();
    }

    @ExceptionHandler(NoSuchElementException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    String notFound(NoSuchElementException e) {
        return e.getMessage();
    }

    @ExceptionHandler(IllegalStateException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    String conflict(IllegalStateException e) {
        return e.getMessage();
    }
}
