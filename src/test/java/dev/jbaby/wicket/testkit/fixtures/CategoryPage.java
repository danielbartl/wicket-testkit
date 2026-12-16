package dev.jbaby.wicket.testkit.fixtures;

import org.apache.wicket.ajax.AjaxRequestTarget;
import org.apache.wicket.ajax.markup.html.AjaxLink;
import org.apache.wicket.markup.html.WebPage;
import org.apache.wicket.markup.html.basic.Label;

/// A page whose text a reader sees differs from its markup. Its markup has a title, a style, a
/// script, a comment and a template that show nothing, words split by inline tags, character
/// references, table cells, a select offering a category no longer in use, and a long paragraph.
///
/// ```
/// customer   Label "Tom & Jerry", escaped in the markup
/// suffix     Label "et", in a wicket:container right after "Wick"
/// refresh    AjaxLink, renders customer again
/// ```
public class CategoryPage extends WebPage {

    public CategoryPage() {
        var customer = new Label("customer", "Tom & Jerry");
        add(customer.setOutputMarkupId(true));
        add(new Label("suffix", "et"));
        add(new AjaxLink<Void>("refresh") {
            @Override
            public void onClick(AjaxRequestTarget target) {
                target.add(customer);
            }
        });
    }
}
