package com.ledgerpay.ledger;

import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface LedgerEntryRepository extends JpaRepository<LedgerEntry, Long> {
    Optional<LedgerEntry> findTopByAccountIdOrderBySeqDesc(Long accountId);

    List<LedgerEntry> findByAccountIdOrderBySeqDesc(Long accountId, Pageable page);

    List<LedgerEntry> findByAccountIdAndSeqGreaterThanOrderBySeqAsc(Long accountId, long seq, Pageable page);
}
