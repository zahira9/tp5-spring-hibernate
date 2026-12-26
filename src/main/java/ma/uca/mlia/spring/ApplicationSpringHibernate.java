package ma.uca.mlia.spring;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.transaction.annotation.EnableTransactionManagement;

/**
 * TP 5 : integration de Spring et Hibernate.
 *
 * @EnableTransactionManagement active le traitement des @Transactional par un
 * proxy AOP. Spring Boot l'active deja via JpaBaseConfiguration ; l'annotation
 * est conservee ici pour rendre le mecanisme explicite.
 */
@SpringBootApplication
@EnableTransactionManagement
public class ApplicationSpringHibernate {

    public static void main(String[] args) {
        SpringApplication.run(ApplicationSpringHibernate.class, args)
                .close();
    }
}
