package com.example.library.audit;

import com.example.library.entity.AuditRevision;

import org.hibernate.envers.RevisionListener;

/** ЛР11 — Envers викликає при створенні кожної ревізії: записує, хто зробив зміну (той самий CurrentAuditor). */
public class AuditRevisionListener implements RevisionListener {

    @Override
    public void newRevision(Object revisionEntity) {
        ((AuditRevision) revisionEntity).setUsername(CurrentAuditor.resolve());
    }
}
