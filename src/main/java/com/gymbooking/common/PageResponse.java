package com.gymbooking.common;

import java.util.List;

import lombok.Value;

@Value
public class PageResponse<T> {
    List<T> items;
    int page;
    int size;
    long total;
}
