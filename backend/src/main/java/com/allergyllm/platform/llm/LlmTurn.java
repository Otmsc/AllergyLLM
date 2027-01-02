package com.allergyllm.platform.llm;

public record LlmTurn(String role, String content) {

    public static LlmTurn system(String content) {
        return new LlmTurn("system", content);
    }

    public static LlmTurn user(String content) {
        return new LlmTurn("user", content);
    }

    public static LlmTurn assistant(String content) {
        return new LlmTurn("assistant", content);
    }
}
