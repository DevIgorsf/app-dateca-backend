package com.dat.dateca.domain.course;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CourseRepository extends JpaRepository<Course, Long> {

    List<Course> findByProfessorListId(Long professorId);

    @org.springframework.data.jpa.repository.Query(value = """
            select c.* from course c left join (
                select cp.course_id, min(p.name) as nome from course_professor_list cp
                join professors p on p.id = cp.professor_list_id group by cp.course_id
            ) nomes on nomes.course_id = c.id
            order by case when :ascendente then nomes.nome end asc,
                     case when not :ascendente then nomes.nome end desc, c.id
            """, countQuery = "select count(*) from course", nativeQuery = true)
    org.springframework.data.domain.Page<Course> porProfessor(boolean ascendente, org.springframework.data.domain.Pageable pagina);

    long count();
}
