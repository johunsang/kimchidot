package com.kekestudio.kimchi

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class GoogleWorkspaceTest {
    @Test fun firstReadUsesConsentTokenAndRetriesExpiredTokenOnce() {
        val events = mutableListOf<String>()
        val rows = GoogleWorkspace.DRIVE.readWithRefresh("first", {
            events += "refresh"
            "fresh"
        }, { events += "clear $it" }) { token ->
            events += "read $token"
            if (token == "first") throw GoogleWorkspace.ExpiredToken()
            listOf("report")
        }
        assertEquals(listOf("report"), rows)
        assertEquals(listOf("read first", "clear first", "refresh", "read fresh"), events)
    }

    @Test fun repeatedUnauthorizedResponseStopsAndRequestsConsent() {
        val discarded = mutableListOf<String>()
        val rows = GoogleWorkspace.DRIVE.readWithRefresh("old", { "new" }, discarded::add) {
            throw GoogleWorkspace.ExpiredToken()
        }
        assertNull(rows)
        assertEquals(listOf("old", "new"), discarded)
    }

    @Test fun unrelatedNetworkFailureDoesNotDiscardAuthorization() {
        val network = java.io.IOException("offline")
        val failure = runCatching {
            GoogleWorkspace.DRIVE.readWithRefresh("valid", { error("unexpected refresh") },
                { error("unexpected clear") }) { throw network }
        }.exceptionOrNull()
        assertSame(network, failure)
    }

    @Test fun gmailReadsTheInboxAndOnlyReturnsSelectedHeaders() {
        var calls = 0
        val rows = GoogleWorkspace.GMAIL.fetchRows("", 7) { path, params ->
            calls++
            if (path.endsWith("/messages")) {
                assertEquals("INBOX", params["labelIds"])
                JSONObject("""{"messages":[{"id":"abc"}]}""")
            } else {
                assertTrue(path.endsWith("/abc"))
                assertEquals("metadata", params["format"])
                JSONObject("""{"payload":{"headers":[{"name":"Subject","value":"Meeting"},{"name":"From","value":"Sam"},{"name":"X-Private","value":"excluded"}]}}""")
            }
        }
        assertEquals(2, calls)
        assertEquals(listOf("Sam · Meeting"), rows)
    }

    @Test fun docsFiltersSharedAndStarredDocumentsAndPreservesSearchText() {
        for ((view, filter) in listOf(GoogleWorkspace.FileView.SHARED to "sharedWithMe",
                GoogleWorkspace.FileView.STARRED to "starred = true")) {
            val files = GoogleWorkspace.DOCS.listFiles("A's", view) { _, params ->
                assertEquals("trashed = false and $filter and mimeType = 'application/vnd.google-apps.document' and name contains 'A\\'s'", params["q"])
                JSONObject("""{"files":[{"name":"A's notes","webViewLink":"https://docs.google.com/document/d/123/edit"}]}""")
            }
            assertEquals("A's notes", files.single().name)
        }
        assertSame(GoogleWorkspace.DOCS, GoogleWorkspace.named("구글 독스"))
    }

    @Test fun calendarKeepsAllDayDatesAndSearchText() {
        val rows = GoogleWorkspace.CALENDAR.fetchRows("회의", 7) { _, params ->
            assertEquals("회의", params["q"])
            assertEquals("startTime", params["orderBy"])
            JSONObject("""{"items":[{"summary":"회의","start":{"date":"2026-11-18"}}]}""")
        }
        assertEquals(listOf("2026-11-18  회의"), rows)
    }

    @Test fun driveEscapesUserSuppliedSearchTerms() {
        val rows = GoogleWorkspace.DRIVE.fetchRows("Kim's", 7) { _, params ->
            assertEquals("trashed = false and name contains 'Kim\\'s'", params["q"])
            JSONObject("""{"files":[{"name":"notes","webViewLink":"https://drive.google.com/example"}]}""")
        }
        assertEquals(listOf("notes · https://drive.google.com/example"), rows)
    }

    @Test fun tasksSearchesIncompleteItemsAndHandlesAnEmptyList() {
        val rows = GoogleWorkspace.TASKS.fetchRows("Milk", 7) { _, params ->
            assertEquals("false", params["showCompleted"])
            JSONObject("""{"items":[{"title":"Buy milk","due":"2026-11-18T00:00:00Z"},{"title":"Get tea"}]}""")
        }
        assertEquals(listOf("Buy milk · 2026-11-18"), rows)
        assertTrue(GoogleWorkspace.TASKS.fetchRows("", 7) { _, _ -> JSONObject() }.isEmpty())
    }
}
