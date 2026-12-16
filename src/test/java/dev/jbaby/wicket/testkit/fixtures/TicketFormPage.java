package dev.jbaby.wicket.testkit.fixtures;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import org.apache.wicket.markup.html.WebMarkupContainer;
import org.apache.wicket.markup.html.WebPage;
import org.apache.wicket.markup.html.basic.Label;
import org.apache.wicket.markup.html.form.Form;
import org.apache.wicket.markup.html.form.TextField;
import org.apache.wicket.markup.html.form.upload.FileUpload;
import org.apache.wicket.markup.html.form.upload.FileUploadField;
import org.apache.wicket.markup.html.form.upload.MultiFileUploadField;
import org.apache.wicket.markup.html.panel.Panel;
import org.apache.wicket.model.Model;
import org.apache.wicket.model.util.ListModel;

/// A page with a form to raise a ticket with files attached:
///
/// ```
/// ticket          Form, multipart, records the files it receives in received
///   title         TextField, label "Title"
///   images        Dropzone
///     input       FileUploadField, label "Images"
///   invoice       FileUploadField, label "Invoice"
///   gallery       container
///     front       FileUploadField
///     back        FileUploadField
///   scan          FileUploadField, disabled
///   archive       Dropzone
///     input       FileUploadField, label "Archive", disabled
///   hidden        Dropzone
///     input       FileUploadField, label "Hidden", invisible
///   extras        MultiFileUploadField
/// received        Label, "<field>: <file name> <content type> <size>" for every file, separated by ", "
/// ```
public class TicketFormPage extends WebPage {

    /// A file field as a component library wraps it: a panel around an input with a label.
    public static class Dropzone extends Panel {

        public Dropzone(String id, String label) {
            super(id);
            add(new FileUploadField("input", new ListModel<>()).setLabel(Model.of(label)));
        }

        FileUploadField input() {
            return (FileUploadField) get("input");
        }
    }

    private final List<String> received = new ArrayList<>();

    public TicketFormPage() {
        var images = new Dropzone("images", "Images");
        var invoice = new FileUploadField("invoice", new ListModel<>());
        var extras = new MultiFileUploadField("extras", new ListModel<>(new ArrayList<>()));
        var form = new Form<Void>("ticket") {
            @Override
            protected void onSubmit() {
                record("images", images.input().getFileUploads());
                record("invoice", invoice.getFileUploads());
                record("extras", extras.getModelObject());
            }
        };
        form.setMultiPart(true);
        form.add(new TextField<>("title", Model.of("")).setLabel(Model.of("Title")));
        form.add(images);
        form.add(invoice.setLabel(Model.of("Invoice")));
        form.add(new WebMarkupContainer("gallery")
            .add(new FileUploadField("front", new ListModel<>()), new FileUploadField("back", new ListModel<>())));
        form.add(new FileUploadField("scan", new ListModel<>()).setEnabled(false));
        var archive = new Dropzone("archive", "Archive");
        archive.input().setEnabled(false);
        form.add(archive);
        var hidden = new Dropzone("hidden", "Hidden");
        hidden.input().setVisible(false);
        form.add(hidden);
        form.add(extras);
        add(form);
        add(new Label("received", () -> String.join(", ", received)));
    }

    private void record(String field, Collection<FileUpload> uploads) {
        for (var upload : uploads) {
            received.add(field + ": " + upload.getClientFileName() + " " + upload.getContentType() + " " + upload.getSize());
        }
    }
}
