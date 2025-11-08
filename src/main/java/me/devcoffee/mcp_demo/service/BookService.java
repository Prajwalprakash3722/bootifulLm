package me.devcoffee.mcp_demo.service;

import me.devcoffee.mcp_demo.annotation.AIFunction;
import me.devcoffee.mcp_demo.model.Book;
import me.devcoffee.mcp_demo.repository.BookRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import jakarta.annotation.PostConstruct;
import java.util.List;
import java.util.Optional;

@Service
public class BookService {

    @Autowired
    private BookRepository bookRepository;

    @PostConstruct
    public void initSampleData() {
        if (bookRepository.count() == 0) {
            bookRepository.save(new Book(null, "1984", "George Orwell"));
            bookRepository.save(new Book(null, "Animal Farm", "George Orwell"));
            bookRepository.save(new Book(null, "To Kill a Mockingbird", "Harper Lee"));
            bookRepository.save(new Book(null, "The Great Gatsby", "F. Scott Fitzgerald"));
            bookRepository.save(new Book(null, "Pride and Prejudice", "Jane Austen"));
            bookRepository.save(new Book(null, "Emma", "Jane Austen"));
            System.out.println("Initialized sample books data");
        }
    }

    @AIFunction(
        name = "findBooksByAuthor",
        description = "Finds all books written by a specific author",
        parameters = {
            "author:string:The author name to search for"
        },
        requiresConfirmation = false
    )
    public String findBooksByAuthor(String author) {
        List<Book> books = bookRepository.findByAuthorContainingIgnoreCase(author);

        System.out.println("BookService: Searching for books by author - " + author);

        if (books.isEmpty()) {
            return String.format("No books found by author: %s", author);
        }

        StringBuilder result = new StringBuilder();
        result.append(String.format("Found %d book(s) by %s:\n", books.size(), author));
        for (Book book : books) {
            result.append(String.format("- %s (ID: %d)\n", book.getTitle(), book.getId()));
        }

        return result.toString();
    }

    @AIFunction(
        name = "addBook",
        description = "Adds a new book to the library",
        parameters = {
            "title:string:The book title",
            "author:string:The book author"
        }
    )
    public String addBook(String title, String author) {
        Book book = new Book();
        book.setTitle(title);
        book.setAuthor(author);

        Book saved = bookRepository.save(book);
        System.out.println("BookService: Added book - " + saved);

        return String.format("Successfully added book: %s by %s (ID: %d)",
            saved.getTitle(), saved.getAuthor(), saved.getId());
    }

    @AIFunction(
        name = "getBookById",
        description = "Retrieves a book by its ID",
        parameters = {
            "id:string:The book's ID"
        },
        requiresConfirmation = false
    )
    public String getBookById(String id) {
        Long bookId = Long.parseLong(id);
        Optional<Book> book = bookRepository.findById(bookId);

        if (book.isPresent()) {
            Book b = book.get();
            return String.format("Book found: %s by %s (ID: %d)",
                b.getTitle(), b.getAuthor(), b.getId());
        } else {
            return "Book not found with ID: " + id;
        }
    }

    @AIFunction(
        name = "getAllBooks",
        description = "Retrieves all books in the library",
        parameters = {},
        requiresConfirmation = false
    )
    public String getAllBooks() {
        List<Book> books = bookRepository.findAll();

        if (books.isEmpty()) {
            return "No books found in the library";
        }

        StringBuilder result = new StringBuilder();
        result.append(String.format("Found %d book(s) in the library:\n", books.size()));
        for (Book book : books) {
            result.append(String.format("- %s by %s (ID: %d)\n",
                book.getTitle(), book.getAuthor(), book.getId()));
        }

        return result.toString();
    }

    @AIFunction(
        name = "updateBook",
        description = "Updates an existing book's information",
        parameters = {
            "id:string:The book's ID",
            "title:string:The new book title",
            "author:string:The new author name"
        }
    )
    public String updateBook(String id, String title, String author) {
        Long bookId = Long.parseLong(id);
        Optional<Book> bookOpt = bookRepository.findById(bookId);

        if (!bookOpt.isPresent()) {
            return "Error: Book not found with ID: " + id;
        }

        Book book = bookOpt.get();
        book.setTitle(title);
        book.setAuthor(author);

        Book updated = bookRepository.save(book);
        return String.format("Successfully updated book: %s by %s (ID: %d)",
            updated.getTitle(), updated.getAuthor(), updated.getId());
    }

    @AIFunction(
        name = "deleteBook",
        description = "Deletes a book from the library by its ID",
        parameters = {
            "id:string:The book's ID to delete"
        }
    )
    public String deleteBook(String id) {
        Long bookId = Long.parseLong(id);

        if (!bookRepository.existsById(bookId)) {
            return "Error: Book not found with ID: " + id;
        }

        bookRepository.deleteById(bookId);
        return "Successfully deleted book with ID: " + id;
    }

    @AIFunction(
        name = "searchBooksByTitle",
        description = "Searches for books by title",
        parameters = {
            "title:string:The title or partial title to search for"
        },
        requiresConfirmation = false
    )
    public String searchBooksByTitle(String title) {
        List<Book> books = bookRepository.findByTitleContainingIgnoreCase(title);

        if (books.isEmpty()) {
            return String.format("No books found with title containing: %s", title);
        }

        StringBuilder result = new StringBuilder();
        result.append(String.format("Found %d book(s) matching '%s':\n", books.size(), title));
        for (Book book : books) {
            result.append(String.format("- %s by %s (ID: %d)\n",
                book.getTitle(), book.getAuthor(), book.getId()));
        }

        return result.toString();
    }
}
