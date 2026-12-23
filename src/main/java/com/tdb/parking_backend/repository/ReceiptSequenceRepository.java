package com.tdb.parking_backend.repository;

import com.tdb.parking_backend.entity.ReceiptSequence;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Transactional(propagation = Propagation.MANDATORY)
public interface ReceiptSequenceRepository
        extends JpaRepository<ReceiptSequence, ReceiptSequence.ReceiptSequenceId> {
    // Must join the booking transaction so a failed booking also rolls back allocation.
    default long nextSequence(String groundCode, int financialYear) {
        initialize(groundCode, financialYear);
        increment(groundCode, financialYear);
        return currentSequence(groundCode, financialYear);
    }

    // JPQL has no conflict-safe insert. The primary key arbitrates simultaneous first use.
    @Modifying
    @Query(
            value =
                    """
            INSERT INTO receipt_sequences (ground_code, receipt_year, last_sequence)
            VALUES (:groundCode, :financialYear, 0) ON CONFLICT DO NOTHING
            """,
            nativeQuery = true)
    int initialize(
            @Param("groundCode") String groundCode, @Param("financialYear") int financialYear);

    // The update locks only this ground/year row until the booking transaction completes.
    @Modifying
    @Query(
            """
            update ReceiptSequence r set r.lastSequence = r.lastSequence + 1
            where r.groundCode = :groundCode and r.receiptYear = :financialYear
            """)
    int increment(
            @Param("groundCode") String groundCode, @Param("financialYear") int financialYear);

    @Query(
            """
            select r.lastSequence from ReceiptSequence r
            where r.groundCode = :groundCode and r.receiptYear = :financialYear
            """)
    long currentSequence(
            @Param("groundCode") String groundCode, @Param("financialYear") int financialYear);
}
