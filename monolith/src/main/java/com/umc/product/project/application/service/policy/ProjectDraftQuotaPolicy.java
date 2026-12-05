package com.umc.product.project.application.service.policy;

import org.springframework.stereotype.Component;

import com.umc.product.authorization.domain.SubjectAttributes;
import com.umc.product.project.domain.Project;
import com.umc.product.project.domain.enums.ProjectStatus;

@Component
public class ProjectDraftQuotaPolicy {
    /** 슈퍼어드민만 초안의 공개 준비에 필요한 TO를 설정할 수 있다. */
    public boolean canEdit(Project project, SubjectAttributes subject) {
        if (project.getStatus() != ProjectStatus.DRAFT) {
            return false;
        }
        var authority = subject.toAuthoritySnapshot();
        return authority.isSuperAdmin();
    }
}
