package dev.jbaby.wicket.testkit.fixtures;

import static java.util.stream.Collectors.joining;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import org.apache.wicket.markup.html.WebPage;
import org.apache.wicket.markup.html.basic.Label;
import org.apache.wicket.markup.html.form.CheckBoxMultipleChoice;
import org.apache.wicket.markup.html.form.ChoiceRenderer;
import org.apache.wicket.markup.html.form.DropDownChoice;
import org.apache.wicket.markup.html.form.Form;
import org.apache.wicket.model.LoadableDetachableModel;
import org.apache.wicket.model.PropertyModel;

/// A form whose choices are entities, loaded again for every request, as from a database:
///
/// ```
/// member      Form; submitting it sets result to "<country code> as <role names>", or "nowhere"
///             without a country and "nobody" without roles
///   country   DropDownChoice of the Countries AT, DE and DK
///   roles     CheckBoxMultipleChoice of the Roles admin, editor and viewer
/// result      Label, "not submitted" at first
/// ```
///
/// Like many JPA entities, a `Country` and a `Role` equal only themselves.
public class MembershipPage extends WebPage {

    /// A country, as an entity: equal only to itself.
    public static final class Country implements Serializable {

        private final String code;

        public Country(String code) {
            this.code = code;
        }

        public String code() {
            return code;
        }

        @Override
        public String toString() {
            return "Country[" + code + "]";
        }
    }

    /// A role, as an entity: equal only to itself.
    public static final class Role implements Serializable {

        private final String name;

        public Role(String name) {
            this.name = name;
        }

        public String name() {
            return name;
        }

        @Override
        public String toString() {
            return "Role[" + name + "]";
        }
    }

    Country country;
    Collection<Role> roles = new ArrayList<>();
    String result = "not submitted";

    public MembershipPage() {
        var member = new Form<Void>("member") {
            @Override
            protected void onSubmit() {
                result = (country == null ? "nowhere" : country.code()) + " as "
                    + (roles.isEmpty() ? "nobody" : roles.stream().map(Role::name).sorted().collect(joining(", ")));
            }
        };
        member.add(new DropDownChoice<>("country", PropertyModel.<Country>of(this, "country"),
            new LoadableDetachableModel<List<Country>>() {
                @Override
                protected List<Country> load() {
                    return List.of(new Country("AT"), new Country("DE"), new Country("DK"));
                }
            }, new ChoiceRenderer<>("code", "code")));
        member.add(new CheckBoxMultipleChoice<>("roles", PropertyModel.<Collection<Role>>of(this, "roles"),
            new LoadableDetachableModel<List<Role>>() {
                @Override
                protected List<Role> load() {
                    return List.of(new Role("admin"), new Role("editor"), new Role("viewer"));
                }
            }, new ChoiceRenderer<>("name", "name")));
        add(member);
        add(new Label("result", PropertyModel.of(this, "result")));
    }
}
