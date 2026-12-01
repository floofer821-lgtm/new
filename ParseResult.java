package dev.magicmod.magic.core.language;

import java.util.List;

/** Outcome of language interpretation (stages 2–7). Never partially executable: either OK or not. */
public record ParseResult(Status status, Ast.Program program, List<Token> tokens, List<String> messages) {

    public enum Status {
        OK,
        /** Not understood or not supported. Nothing happens in the world. */
        REJECTED
    }

    public boolean ok() {
        return status == Status.OK;
    }

    public static ParseResult rejected(List<Token> tokens, String message) {
        return new ParseResult(Status.REJECTED, new Ast.Program(List.of()), tokens, List.of(message));
    }

    public String tokenDebug() {
        StringBuilder sb = new StringBuilder();
        for (Token t : tokens) sb.append(t).append(' ');
        return sb.toString().trim();
    }
}
