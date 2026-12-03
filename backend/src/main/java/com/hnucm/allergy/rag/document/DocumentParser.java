package com.hnucm.allergy.rag.document;

public interface DocumentParser {

    boolean supports(String extension);

    String parse(byte[] bytes, String fileName);
}
