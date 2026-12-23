package com.tdb.parking_backend.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Data;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.io.Serializable;

@Entity
@Table(name = "receipt_sequences")
@IdClass(ReceiptSequence.Id.class)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ReceiptSequence {
    @jakarta.persistence.Id
    @Column(nullable = false, length = 20)
    private String groundCode;

    @jakarta.persistence.Id
    @Column(nullable = false)
    private int receiptYear;

    @Column(nullable = false)
    private long lastSequence;

    @Data
    @NoArgsConstructor
    public static class Id implements Serializable {
        private String groundCode;
        private int receiptYear;
    }
}
