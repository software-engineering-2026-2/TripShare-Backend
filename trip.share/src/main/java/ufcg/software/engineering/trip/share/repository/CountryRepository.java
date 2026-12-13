package ufcg.software.engineering.trip.share.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import ufcg.software.engineering.trip.share.models.Country;

public interface CountryRepository extends JpaRepository<Country, String> {
}
