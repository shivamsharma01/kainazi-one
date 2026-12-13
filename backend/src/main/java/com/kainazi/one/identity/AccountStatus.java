package com.kainazi.one.identity;

/**
 * Lifecycle status for tenants and user accounts.
 *
 * <ul>
 *   <li>{@link #ACTIVE} — may authenticate, refresh, and access APIs.
 *   <li>{@link #INACTIVE} — offboarded / deactivated; login and refresh fail; JWT filter rejects access.
 * </ul>
 *
 * <p>Historical business data is retained when accounts become {@code INACTIVE}.
 */
public enum AccountStatus {
    ACTIVE,
    INACTIVE
}
