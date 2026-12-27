/* rules tree ROOT            checks the repository's structure
 * rules commit ROOT MESSAGE  checks a pending commit: its message file and what is staged
 *
 * Prints one line per broken rule and returns 1, or 0 when none is broken. Returns 2 when it could not look: a missing
 * folder, git or file. What each rule asks is in docs/reference/rules.md.
 *
 * tree reads the files git knows or would add, so build output and local/ never count. */
