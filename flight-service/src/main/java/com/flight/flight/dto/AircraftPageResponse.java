package com.flight.flight.dto;

import java.util.List;

public class AircraftPageResponse {

    private List<AircraftResponse> content;
    private int page;
    private int size;
    private long totalElements;
    private int totalPages;
    private String sort;

    public AircraftPageResponse() {
    }

    public AircraftPageResponse(List<AircraftResponse> content, int page, int size,
                                long totalElements, int totalPages, String sort) {
        this.content = content;
        this.page = page;
        this.size = size;
        this.totalElements = totalElements;
        this.totalPages = totalPages;
        this.sort = sort;
    }

    public List<AircraftResponse> getContent() {
        return content;
    }

    public void setContent(List<AircraftResponse> content) {
        this.content = content;
    }

    public int getPage() {
        return page;
    }

    public void setPage(int page) {
        this.page = page;
    }

    public int getSize() {
        return size;
    }

    public void setSize(int size) {
        this.size = size;
    }

    public long getTotalElements() {
        return totalElements;
    }

    public void setTotalElements(long totalElements) {
        this.totalElements = totalElements;
    }

    public int getTotalPages() {
        return totalPages;
    }

    public void setTotalPages(int totalPages) {
        this.totalPages = totalPages;
    }

    public String getSort() {
        return sort;
    }

    public void setSort(String sort) {
        this.sort = sort;
    }
}
