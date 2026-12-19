package com.justjava.justbaf.repository.api;
public record PreparedModel(byte[] xml,String checksum) {
    public PreparedModel {xml=xml.clone();}
    @Override public byte[] xml() {return xml.clone();}
}
