package com.swordfish.lemuroid.lib.savesync.github

/** Everything that can stop a sync, in the terms a person can act on. */
enum class GitHubProblem {
    /** No answer: no connection, or GitHub took too long. Tried again later by itself. */
    OFFLINE,

    /** The token is wrong, expired or revoked. */
    BAD_TOKEN,

    /** No such repo, or the token does not cover it. GitHub answers the same for both. */
    NO_REPO,

    /** The token may read this repo but not write to it. */
    READ_ONLY_TOKEN,

    /** Saves are only ever sent to a private repo. */
    PUBLIC_REPO,

    NO_BRANCH,

    /** An empty repo can only be started on its default branch. */
    EMPTY_REPO_OTHER_BRANCH,

    /** Too many requests. What was already sent stays, and the next sync carries on. */
    RATE_LIMITED,

    /** Someone else moved the branch while this sync was writing. Retried within the sync. */
    BRANCH_MOVED,

    /** A game is open, and would write its own save over the restored one when it is closed. */
    GAME_OPEN,

    /** Anything else, including an answer that makes no sense. */
    UNEXPECTED,
}

/** [message] is for the log, and never holds the token. */
class GitHubException(
    val problem: GitHubProblem,
    message: String,
    cause: Throwable? = null,
) : Exception(message, cause)
