package io.learn.mongo.service;

import io.learn.mongo.domain.SpreadHeader;
import io.learn.mongo.domain.SpreadStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.support.PageableExecutionUtils;
import org.springframework.stereotype.Service;

/**
 * When the filters are optional, method names are not enough, so we build the query by hand with
 * MongoTemplate. fx-settings does this in SpreadMatrixHeaderService.findAll / countAdvanced.
 */
@Service
public class SpreadSearchService {

    private final MongoTemplate template;

    public SpreadSearchService(MongoTemplate template) {
        this.template = template;
    }

    public Page<SpreadHeader> search(SpreadStatus status, String segment, String product, int page, int size) {
        Query query = new Query();
        if (status != null) {
            query.addCriteria(Criteria.where("status").is(status));
        }
        if (segment != null && !segment.isBlank()) {
            query.addCriteria(Criteria.where("segment").is(segment));
        }
        if (product != null && !product.isBlank()) {
            // case-insensitive "contains" search
            query.addCriteria(Criteria.where("product").regex(java.util.regex.Pattern.quote(product), "i"));
        }

        Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));
        long total = template.count(Query.of(query).limit(-1).skip(-1), SpreadHeader.class);
        var content = template.find(Query.of(query).with(pageable), SpreadHeader.class);
        return PageableExecutionUtils.getPage(content, pageable, () -> total);
    }
}
