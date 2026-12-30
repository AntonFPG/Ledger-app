package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface LedgerDao {

    // --- Admin Profile ---
    @Query("SELECT * FROM admin_profile WHERE id = 'admin_profile' LIMIT 1")
    fun observeAdminProfile(): Flow<AdminProfile?>

    @Query("SELECT * FROM admin_profile WHERE id = 'admin_profile' LIMIT 1")
    suspend fun getAdminProfile(): AdminProfile?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAdminProfile(profile: AdminProfile)

    // --- Borrowers ---
    @Query("SELECT * FROM borrowers ORDER BY fullName COLLATE NOCASE ASC")
    fun observeBorrowers(): Flow<List<Borrower>>

    @Query("SELECT * FROM borrowers ORDER BY fullName COLLATE NOCASE ASC")
    suspend fun getAllBorrowers(): List<Borrower>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertBorrower(borrower: Borrower)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBorrowers(borrowers: List<Borrower>)

    @Update
    suspend fun updateBorrower(borrower: Borrower)

    @Query("SELECT * FROM borrowers WHERE id = :borrowerId LIMIT 1")
    suspend fun getBorrowerById(borrowerId: String): Borrower?

    @Query("DELETE FROM borrowers WHERE id = :borrowerId")
    suspend fun deleteBorrowerById(borrowerId: String)

    @Query("DELETE FROM borrowers")
    suspend fun clearBorrowersForRestore()

    // --- Loans ---
    @Query("SELECT * FROM loans ORDER BY createdAtMillis DESC")
    fun observeLoans(): Flow<List<Loan>>

    @Query("SELECT * FROM loans ORDER BY createdAtMillis DESC")
    suspend fun getAllLoans(): List<Loan>

    @Query("SELECT * FROM loans WHERE id = :loanId LIMIT 1")
    fun observeLoan(loanId: String): Flow<Loan?>

    @Query("SELECT * FROM loans WHERE id = :loanId LIMIT 1")
    suspend fun getLoanById(loanId: String): Loan?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertLoan(loan: Loan)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLoans(loans: List<Loan>)

    @Update
    suspend fun updateLoan(loan: Loan)

    @Query("DELETE FROM loans WHERE id = :loanId")
    suspend fun deleteLoanById(loanId: String)

    @Query("DELETE FROM loans")
    suspend fun clearLoansForRestore()

    // --- Installments ---
    @Query("SELECT * FROM installments WHERE loanId = :loanId ORDER BY sequenceNumber ASC")
    fun observeInstallments(loanId: String): Flow<List<Installment>>

    @Query("SELECT * FROM installments WHERE locked = 0 AND status NOT IN ('PAID', 'SETTLED_EARLY', 'WAIVED') ORDER BY dueDateIso ASC, sequenceNumber ASC")
    fun observeAllOpenInstallments(): Flow<List<Installment>>

    @Query("SELECT * FROM installments ORDER BY loanId ASC, sequenceNumber ASC")
    suspend fun getAllInstallments(): List<Installment>

    @Query("SELECT * FROM installments WHERE loanId = :loanId ORDER BY sequenceNumber ASC")
    suspend fun getInstallmentsForLoan(loanId: String): List<Installment>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertInstallments(installments: List<Installment>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertInstallmentsForRestore(installments: List<Installment>)

    @Update
    suspend fun updateInstallment(installment: Installment)

    @Update
    suspend fun updateInstallments(installments: List<Installment>)

    @Query("DELETE FROM installments WHERE loanId = :loanId")
    suspend fun deleteInstallmentsForLoan(loanId: String)

    @Query("DELETE FROM installments")
    suspend fun clearInstallmentsForRestore()

    // --- Append-Only Audit Logs ---
    @Query("SELECT * FROM audit_logs ORDER BY createdAtMillis DESC")
    fun observeAuditLogs(): Flow<List<AuditLog>>

    @Query("SELECT * FROM audit_logs ORDER BY createdAtMillis DESC")
    suspend fun getAllAuditLogs(): List<AuditLog>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAuditLog(log: AuditLog)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAuditLogsForRestore(logs: List<AuditLog>)

    @Query("DELETE FROM audit_logs")
    suspend fun clearAuditLogsForRestore()

    // --- Payment Receipts & Proofs ---
    @Query("SELECT * FROM payment_receipts WHERE loanId = :loanId ORDER BY createdAtMillis DESC")
    fun observeReceiptsForLoan(loanId: String): Flow<List<PaymentReceipt>>

    @Query("SELECT * FROM payment_receipts WHERE loanId = :loanId ORDER BY createdAtMillis DESC")
    suspend fun getReceiptsForLoan(loanId: String): List<PaymentReceipt>

    @Query("SELECT * FROM payment_receipts ORDER BY createdAtMillis DESC")
    suspend fun getAllReceipts(): List<PaymentReceipt>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertReceipt(receipt: PaymentReceipt)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertReceiptsForRestore(receipts: List<PaymentReceipt>)

    @Query("DELETE FROM payment_receipts WHERE loanId = :loanId")
    suspend fun deleteReceiptsForLoan(loanId: String)

    @Query("DELETE FROM payment_receipts")
    suspend fun clearReceiptsForRestore()
}
