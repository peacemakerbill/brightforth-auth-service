package com.brightforth.auth.controllers;

import org.bson.Document;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** Ids of accounts that have been erased, so the other services can remove what they hold about them. */
@RestController
public class Erasures {
    private final MongoTemplate mongo;

    public Erasures(MongoTemplate mongo) {
        this.mongo = mongo;
    }

    @GetMapping(value = "/internal/erasures", produces = MediaType.TEXT_PLAIN_VALUE)
    public String list() {
        Query q = Query.query(Criteria.where("email").regex("@deleted\\.invalid$"));
        q.fields().include("_id");
        StringBuilder out = new StringBuilder();
        for (Document d : mongo.find(q, Document.class, "users")) out.append(d.get("_id")).append('\n');
        return out.toString();
    }
}
