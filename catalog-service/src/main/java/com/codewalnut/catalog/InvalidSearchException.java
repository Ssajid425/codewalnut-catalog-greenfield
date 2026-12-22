package com.codewalnut.catalog;

/** Client supplied an invalid search parameter; mapped to HTTP 400. */
public class InvalidSearchException extends RuntimeException {
    public InvalidSearchException(String message) { super(message); }
}
