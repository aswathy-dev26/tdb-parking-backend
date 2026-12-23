package com.tdb.parking_backend.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import java.io.Serial;
import java.io.Serializable;
import lombok.AccessLevel;
import lombok.Data;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "receipt_sequences")
@IdClass(ReceiptSequence.ReceiptSequenceId.class)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ReceiptSequence {
    @Id
    @Column(nullable = false, length = 20)
    private String groundCode;

    @Id
    @Column(nullable = false)
    private int receiptYear;

    @Column(nullable = false)
    private long lastSequence;

    @Data
    @NoArgsConstructor
    public static class ReceiptSequenceId implements Serializable {
        @Serial private static final long serialVersionUID = 1L;

        private String groundCode;
        private int receiptYear;
    }
}
