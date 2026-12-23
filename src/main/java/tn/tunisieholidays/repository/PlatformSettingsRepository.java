package tn.tunisieholidays.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import tn.tunisieholidays.domain.PlatformSettings;

public interface PlatformSettingsRepository extends JpaRepository<PlatformSettings, Short> {
}
