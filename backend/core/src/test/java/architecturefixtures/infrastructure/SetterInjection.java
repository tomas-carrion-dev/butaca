package architecturefixtures.infrastructure;

import org.springframework.beans.factory.annotation.Autowired;

class SetterInjection {

    private SqlAdapter adapter = new SqlAdapter();

    @Autowired
    void setAdapter(SqlAdapter adapter) {
        this.adapter = adapter;
    }

    SqlAdapter adapter() {
        return adapter;
    }
}
