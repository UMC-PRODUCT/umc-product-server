package com.umc.product.project.application.service.policy;

import org.springframework.stereotype.Component;

import com.umc.product.authorization.domain.SubjectAttributes;
import com.umc.product.project.domain.Project;
import com.umc.product.project.domain.enums.ProjectStatus;

@Component
public class ProjectDraftQuotaPolicy {
    /** 기수·지부 운영 권한에 따라 초안의 TO를 설정할 수 있다. */
    public boolean canEdit(Project project, SubjectAttributes subject) {
        if (project.getStatus() != ProjectStatus.DRAFT) {
            return false;
        }
        var authority = subject.toAuthoritySnapshot();
        return authority.isCentralCoreInGisu(project.getGisuId())
            || authority.isChapterPresidentInGisu(project.getGisuId(), project.getChapterId());
    }
}
