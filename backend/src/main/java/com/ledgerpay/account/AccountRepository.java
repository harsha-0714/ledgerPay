package com.ledgerpay.account;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AccountRepository extends JpaRepository<Account, Long> {

    Optional<Account> findByUserId(Long userId);

    /** SELECT ... FOR UPDATE. Blocks other writers until our transaction ends. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from Account a where a.id = :id")
    Optional<Account> findByIdForUpdate(@Param("id") Long id);

    /**
     * Single-statement conditional debit. The WHERE clause is the guard, so check and write are one
     * atomic step inside InnoDB. Returns 0 if funds were insufficient.
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update Account a set a.balance = a.balance - :amt, a.version = a.version + 1 "
            + "where a.id = :id and (a.allowNegative = true or a.balance >= :amt)")
    int debitIfSufficient(@Param("id") Long id, @Param("amt") long amt);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update Account a set a.balance = a.balance + :amt, a.version = a.version + 1 where a.id = :id")
    int credit(@Param("id") Long id, @Param("amt") long amt);

    // Scalar projections never load an Account entity, so they cannot poison the persistence
    // context with a stale copy before a locking read.
    @Query("select a.balance from Account a where a.id = :id")
    Long findBalance(@Param("id") Long id);

    @Query("select a.currency from Account a where a.id = :id")
    Optional<String> findCurrency(@Param("id") Long id);

    @Query("select a.userId from Account a where a.id = :id")
    Optional<Long> findUserId(@Param("id") Long id);
}
