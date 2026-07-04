package com.paymentsystem.model.enums;

/**
 * Every ledger entry is either a DEBIT or a CREDIT.
 * For every transaction, the sum of debits must equal the sum of credits.
 * This is the core invariant of double-entry bookkeeping.
 */
public enum EntryType {
    DEBIT,
    CREDIT
}
